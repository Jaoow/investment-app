package dev.jaoow.investmentapp.application.service.recommendation;

import dev.jaoow.investmentapp.application.dto.request.SuggestionRequest;
import dev.jaoow.investmentapp.application.dto.response.ExcludedSuggestionResponse;
import dev.jaoow.investmentapp.application.dto.response.SuggestionItemResponse;
import dev.jaoow.investmentapp.application.dto.response.SuggestionResponse;
import dev.jaoow.investmentapp.application.exception.MarketDataUnavailableException;
import dev.jaoow.investmentapp.application.exception.InvalidCurrencyException;
import dev.jaoow.investmentapp.application.exception.PortfolioNotFoundException;
import dev.jaoow.investmentapp.application.exception.PositionQuotesUnavailableException;
import dev.jaoow.investmentapp.application.model.AssetConsolidation;
import dev.jaoow.investmentapp.application.model.MarketQuote;
import dev.jaoow.investmentapp.application.service.MarketQuoteLoader;
import dev.jaoow.investmentapp.application.service.MarketAllocationSource;
import dev.jaoow.investmentapp.application.service.consolidation.AssetConsolidationService;
import dev.jaoow.investmentapp.domain.entity.AssetAllocation;
import dev.jaoow.investmentapp.domain.entity.CategoryAllocation;
import dev.jaoow.investmentapp.domain.entity.Portfolio;
import dev.jaoow.investmentapp.domain.entity.PortfolioAssetPreference;
import dev.jaoow.investmentapp.domain.model.AssetCategory;
import dev.jaoow.investmentapp.domain.repository.PortfolioRepository;
import dev.jaoow.investmentapp.domain.repository.InvestmentMarketRepository;
import dev.jaoow.investmentapp.domain.repository.TickerRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@Slf4j
public class SuggestionService {

    private static final BigDecimal ONE_HUNDRED = BigDecimal.valueOf(100);

    private final PortfolioRepository portfolioRepository;
    private final AssetConsolidationService assetConsolidationService;
    private final MarketQuoteLoader marketQuoteLoader;
    private final RecommendationAllocator recommendationAllocator;
    private final InvestmentMarketRepository marketRepository;
    private final MarketAllocationSource allocationSource;
    private final TickerRepository tickerRepository;
    private final BigDecimal gapTieTolerancePp;

    public SuggestionService(
            PortfolioRepository portfolioRepository,
            AssetConsolidationService assetConsolidationService,
            MarketQuoteLoader marketQuoteLoader,
            RecommendationAllocator recommendationAllocator,
            InvestmentMarketRepository marketRepository,
            MarketAllocationSource allocationSource,
            TickerRepository tickerRepository,
            @Value("${investize.recommendations.gap-tie-tolerance-pp:0.10}") BigDecimal gapTieTolerancePp) {
        this.portfolioRepository = portfolioRepository;
        this.assetConsolidationService = assetConsolidationService;
        this.marketQuoteLoader = marketQuoteLoader;
        this.recommendationAllocator = recommendationAllocator;
        this.marketRepository = marketRepository;
        this.allocationSource = allocationSource;
        this.tickerRepository = tickerRepository;
        this.gapTieTolerancePp = gapTieTolerancePp;
    }

    @Transactional(readOnly = true)
    @PreAuthorize("hasRole('USER') and @portfolioSecurity.isOwner(#portfolioId, authentication)")
    public SuggestionResponse suggest(Long portfolioId, SuggestionRequest request) {
        Portfolio portfolio = portfolioRepository.findById(portfolioId)
                .orElseThrow(() -> new PortfolioNotFoundException(portfolioId));
        String marketCurrency = marketRepository.findById(portfolio.getMarketCode())
                .orElseThrow(() -> new MarketDataUnavailableException("Portfolio market is unavailable."))
                .getCurrencyCode();
        if (request.getCurrency() != null && !marketCurrency.equals(request.getCurrency())) {
            throw new InvalidCurrencyException("Requested currency does not match portfolio market currency.");
        }

        Map<String, BigDecimal> quantities = assetConsolidationService.processAssetMovements(portfolio).stream()
                .collect(Collectors.toMap(AssetConsolidation::getTickerSymbol, AssetConsolidation::getTotalQuantity));
        List<CategoryAllocation> categoryAllocations = allocationSource.allocations(portfolio);
        Map<String, BigDecimal> targetPercentages = effectiveTargetPercentages(categoryAllocations);
        Map<String, AssetCategory> categories = new HashMap<>();
        categoryAllocations.forEach(category -> category.getAssetAllocations().forEach(asset ->
                categories.put(asset.getTickerSymbol(), category.getCategory())));
        if (portfolio.getParentPortfolioId() != null) {
            quantities.keySet().forEach(symbol -> categories.put(symbol, AssetCategory.EQUITIES));
        } else {
            Set<String> missingCategories = new HashSet<>(quantities.keySet());
            missingCategories.removeAll(categories.keySet());
            tickerRepository.findAllById(missingCategories).forEach(ticker -> {
                if (ticker.getCategory() != null) categories.put(ticker.getSymbol(), ticker.getCategory());
            });
        }
        quantities.keySet().forEach(symbol -> {
            if (!categories.containsKey(symbol)) {
                throw new MarketDataUnavailableException("Asset category is unavailable for " + symbol + ".");
            }
        });
        Map<String, PortfolioAssetPreference> preferences = allocationSource.preferences(portfolio).stream()
                .collect(Collectors.toMap(PortfolioAssetPreference::getTickerSymbol, preference -> preference));

        List<ExcludedSuggestionResponse> excluded = new ArrayList<>();
        Set<String> quoteSymbols = new HashSet<>();
        Set<String> enabledSymbols = new HashSet<>();
        targetPercentages.keySet().stream().sorted().forEach(ticker -> {
            PortfolioAssetPreference preference = preferences.get(ticker);
            if (preference != null && !preference.isContributionEnabled()) {
                excluded.add(new ExcludedSuggestionResponse(ticker, "Ativo desabilitado para sugestões de aporte."));
            } else {
                enabledSymbols.add(ticker);
                if (preference == null || preference.getPriceCeiling() == null) {
                    excluded.add(new ExcludedSuggestionResponse(ticker, "Cadastre um preço teto para este ativo nesta carteira."));
                } else {
                    quoteSymbols.add(ticker);
                }
            }
        });
        Map<String, MarketQuote> quotes = new HashMap<>(loadPositionQuotes(portfolio.getMarketCode(), quantities.keySet(), marketCurrency));
        Set<String> unheldSymbols = new HashSet<>(quoteSymbols);
        unheldSymbols.removeAll(quantities.keySet());
        try {
            quotes.putAll(loadFreshQuotes(portfolio.getMarketCode(), unheldSymbols, marketCurrency));
        } catch (MarketDataUnavailableException exception) {
            log.warn("Unable to load candidate quotes in batch; checking candidates individually", exception);
            unheldSymbols.stream().sorted().forEach(symbol -> {
                try {
                    quotes.putAll(loadFreshQuotes(portfolio.getMarketCode(), Set.of(symbol), marketCurrency));
                } catch (MarketDataUnavailableException candidateException) {
                    log.warn("Quote unavailable for contribution candidate {}", symbol, candidateException);
                    excluded.add(new ExcludedSuggestionResponse(symbol, "Cotação indisponível ou desatualizada."));
                }
            });
        }
        Set<String> eligibleSymbols = new HashSet<>();
        quoteSymbols.stream().sorted().forEach(ticker -> {
            if (!quotes.containsKey(ticker)) {
                return;
            } else if (quotes.get(ticker).price().compareTo(preferences.get(ticker).getPriceCeiling()) > 0) {
                excluded.add(new ExcludedSuggestionResponse(ticker, "Cotação acima do preço teto configurado."));
            } else {
                eligibleSymbols.add(ticker);
            }
        });
        Map<AssetCategory, BigDecimal> categoryTargets = new HashMap<>();
        categoryAllocations.forEach(category -> {
            if (category.getAssetAllocations().stream().anyMatch(asset -> enabledSymbols.contains(asset.getTickerSymbol()))) {
                categoryTargets.put(category.getCategory(), category.getTargetPercentage());
            }
        });
        BigDecimal totalCategoryTarget = categoryTargets.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        Map<AssetCategory, BigDecimal> eligibleAssetTargets = new HashMap<>();
        enabledSymbols.forEach(symbol -> eligibleAssetTargets.merge(categories.get(symbol),
                targetPercentages.get(symbol), BigDecimal::add));
        Map<String, BigDecimal> normalizedTargets = new HashMap<>();
        eligibleSymbols.forEach(symbol -> {
            AssetCategory category = categories.get(symbol);
            BigDecimal categoryShare = categoryTargets.get(category).divide(totalCategoryTarget, 16, RoundingMode.HALF_UP);
            BigDecimal assetShare = targetPercentages.get(symbol)
                    .divide(eligibleAssetTargets.get(category), 16, RoundingMode.HALF_UP);
            normalizedTargets.put(symbol, categoryShare.multiply(assetShare).multiply(ONE_HUNDRED));
        });
        BigDecimal currentPortfolioValue = quantities.entrySet().stream()
                .map(entry -> entry.getValue().multiply(quotes.get(entry.getKey()).price()))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal projectedPortfolioValue = currentPortfolioValue.add(request.getAmount());
        Map<AssetCategory, BigDecimal> categoryValues = new HashMap<>();
        quantities.forEach((symbol, quantity) -> categoryValues.merge(categories.get(symbol),
                quantity.multiply(quotes.get(symbol).price()), BigDecimal::add));
        Map<AssetCategory, BigDecimal> categoryHeadroom = new HashMap<>();
        categoryTargets.forEach((category, target) -> categoryHeadroom.put(category,
                projectedPortfolioValue.multiply(target)
                        .divide(totalCategoryTarget, 16, RoundingMode.HALF_UP)
                        .subtract(categoryValues.getOrDefault(category, BigDecimal.ZERO))
                        .max(BigDecimal.ZERO)));

        List<PurchaseCandidate> candidates = buildCandidates(
                normalizedTargets, preferences, quantities, quotes, currentPortfolioValue,
                projectedPortfolioValue, categories);
        Comparator<PurchaseCandidate> order = RecommendationOrder.withTolerance(gapTieTolerancePp, projectedPortfolioValue);
        AllocationResult result = recommendationAllocator.allocate(request.getAmount(), candidates, categoryHeadroom, order);
        List<RecommendationAllocation> allocations = result.allocations();
        Set<String> allocatedSymbols = allocations.stream()
                .map(allocation -> allocation.candidate().tickerSymbol())
                .collect(Collectors.toCollection(HashSet::new));
        BigDecimal remainingAmount = result.remainingAmount();
        candidates.stream().sorted(order).forEach(candidate -> {
            if (allocatedSymbols.contains(candidate.tickerSymbol())) return;
            if (result.remainingCapacity().get(candidate.tickerSymbol()).compareTo(candidate.price()) < 0) {
                excluded.add(new ExcludedSuggestionResponse(candidate.tickerSymbol(),
                        "Meta do ativo ou limite da classe já atingido; o gap restante não comporta uma unidade inteira."));
            } else if (remainingAmount.compareTo(candidate.price()) < 0) {
                excluded.add(new ExcludedSuggestionResponse(candidate.tickerSymbol(),
                        "O aporte/saldo restante não é suficiente para comprar uma unidade inteira."));
            }
        });
        ResidualReason residualReason = result.residualReason();
        if (residualReason == ResidualReason.NO_ELIGIBLE_ASSETS && excluded.stream().anyMatch(item ->
                item.getReason().startsWith("Cotação acima") || item.getReason().startsWith("Cotação indisponível"))) {
            residualReason = ResidualReason.ABOVE_CEILING;
        }

        SuggestionResponse response = new SuggestionResponse();
        response.setRequestedAmount(request.getAmount());
        response.setAllocatedAmount(allocations.stream()
                .map(RecommendationAllocation::estimatedValue)
                .reduce(BigDecimal.ZERO, BigDecimal::add));
        response.setRemainingAmount(remainingAmount);
        response.setRemainingReasonCode(residualReason == null ? null : residualReason.name());
        response.setRemainingReason(residualReason == null ? null : residualReason.message());
        response.setCurrency(marketCurrency);
        response.setItems(allocations.stream()
                .map(allocation -> toResponse(allocation, quotes.get(allocation.candidate().tickerSymbol())))
                .toList());
        response.setExcludedAssets(excluded);
        boolean configurationRequired = targetPercentages.isEmpty();
        response.setConfigurationRequired(configurationRequired);
        response.setConfigurationMessage(configurationRequired
                ? "Defina as metas de alocação dos ativos antes de simular um aporte."
                : null);
        response.setDisclaimer("Sugestão automatizada baseada em regras e dados de mercado; não constitui consultoria financeira nem ordem de compra. Custos e impostos não estão incluídos.");
        return response;
    }

    private Map<String, BigDecimal> effectiveTargetPercentages(List<CategoryAllocation> categoryAllocations) {
        Map<String, BigDecimal> targets = new HashMap<>();
        for (CategoryAllocation categoryAllocation : categoryAllocations) {
            for (AssetAllocation assetAllocation : categoryAllocation.getAssetAllocations()) {
                BigDecimal effectiveTarget = categoryAllocation.getTargetPercentage()
                        .multiply(assetAllocation.getTargetPercentage())
                        .divide(ONE_HUNDRED, 8, RoundingMode.HALF_UP);
                if (effectiveTarget.compareTo(BigDecimal.ZERO) > 0) {
                    targets.put(assetAllocation.getTickerSymbol(), effectiveTarget);
                }
            }
        }
        return targets;
    }

    /** Held positions must all be valued with a fresh quote; every failing ticker is reported at once. */
    private Map<String, MarketQuote> loadPositionQuotes(String marketCode, Set<String> symbols, String currency) {
        try {
            return loadFreshQuotes(marketCode, symbols, currency);
        } catch (MarketDataUnavailableException batchFailure) {
            log.warn("Unable to load position quotes in batch; checking positions individually", batchFailure);
        }
        Map<String, MarketQuote> quotes = new HashMap<>();
        List<String> unavailable = new ArrayList<>();
        symbols.stream().sorted().forEach(symbol -> {
            try {
                quotes.putAll(loadFreshQuotes(marketCode, Set.of(symbol), currency));
            } catch (MarketDataUnavailableException exception) {
                log.warn("Quote unavailable for held position {}", symbol, exception);
                unavailable.add(symbol);
            }
        });
        if (!unavailable.isEmpty()) throw new PositionQuotesUnavailableException(unavailable);
        return quotes;
    }

    private Map<String, MarketQuote> loadFreshQuotes(String marketCode, java.util.Collection<String> symbols, String currency) {
        Map<String, MarketQuote> quotes = marketQuoteLoader.loadFreshForMarket(marketCode, symbols);
        quotes.forEach((symbol, quote) -> {
            if (quote.price() == null || quote.price().signum() <= 0) {
                throw new MarketDataUnavailableException("Quote price is invalid for " + symbol + ".");
            }
            if (!currency.equals(quote.currency())) {
                throw new MarketDataUnavailableException("Quote currency for " + symbol
                        + " does not match requested currency " + currency + ".");
            }
        });
        return quotes;
    }

    private List<PurchaseCandidate> buildCandidates(
            Map<String, BigDecimal> targets,
            Map<String, PortfolioAssetPreference> preferences,
            Map<String, BigDecimal> quantities,
            Map<String, MarketQuote> quotes,
            BigDecimal currentPortfolioValue,
            BigDecimal projectedPortfolioValue,
            Map<String, AssetCategory> categories) {
        List<PurchaseCandidate> candidates = new ArrayList<>();
        targets.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(target -> {
            String ticker = target.getKey();
            PortfolioAssetPreference preference = preferences.get(ticker);
            MarketQuote quote = quotes.get(ticker);
            BigDecimal ceiling = preference.getPriceCeiling();

            BigDecimal currentValue = quantities.getOrDefault(ticker, BigDecimal.ZERO).multiply(quote.price());
            BigDecimal currentPercentage = currentPortfolioValue.compareTo(BigDecimal.ZERO) == 0
                    ? BigDecimal.ZERO
                    : currentValue.multiply(ONE_HUNDRED).divide(currentPortfolioValue, 8, RoundingMode.HALF_UP);
            BigDecimal targetPercentage = target.getValue();
            BigDecimal targetValue = projectedPortfolioValue.multiply(targetPercentage)
                    .divide(ONE_HUNDRED, 8, RoundingMode.HALF_UP);
            BigDecimal headroom = targetValue.subtract(currentValue).max(BigDecimal.ZERO);
            BigDecimal ceilingDiscount = ceiling.subtract(quote.price())
                    .divide(ceiling, 16, RoundingMode.HALF_UP)
                    .multiply(ONE_HUNDRED);

            AssetCategory category = categories.get(ticker);
            BigDecimal currentPctPoints = currentPercentage.setScale(2, RoundingMode.HALF_UP);
            BigDecimal projectedGapPercentage = headroom.multiply(ONE_HUNDRED)
                    .divide(projectedPortfolioValue, 8, RoundingMode.HALF_UP);
            List<String> reasons = new ArrayList<>();
            reasons.add("Desvio projetado de " + projectedGapPercentage.setScale(2, RoundingMode.HALF_UP)
                    + " p.p. abaixo da meta ajustada, antes da distribuição.");
            reasons.add("Cotação " + ceilingDiscount.setScale(2, RoundingMode.HALF_UP)
                    + "% abaixo do preço teto.");

            candidates.add(new PurchaseCandidate(
                    ticker,
                    category,
                    quote.price(),
                    ceiling,
                    currentPctPoints,
                    targetPercentage,
                    ceilingDiscount,
                    quote.dailyChangePercent(),
                    headroom,
                    projectedGapPercentage,
                    reasons
            ));
        });
        return candidates;
    }

    private SuggestionItemResponse toResponse(RecommendationAllocation allocation, MarketQuote quote) {
        PurchaseCandidate candidate = allocation.candidate();
        SuggestionItemResponse item = new SuggestionItemResponse();
        item.setTickerSymbol(candidate.tickerSymbol());
        item.setAssetName(quote.assetName());
        item.setQuantity(allocation.quantity());
        item.setUnitPrice(candidate.price());
        item.setEstimatedValue(allocation.estimatedValue());
        item.setRebalancingValue(allocation.rebalancingValue());
        item.setRedistributedValue(allocation.redistributedValue());
        item.setCeilingPrice(candidate.ceiling());
        item.setCeilingDistancePercentage(candidate.ceilingDistancePercentage().setScale(2, RoundingMode.HALF_UP));
        item.setDailyChangePercent(candidate.dailyChangePercent());
        item.setCurrentPercentage(candidate.currentPercentage());
        item.setTargetPercentage(candidate.targetPercentage().setScale(2, RoundingMode.HALF_UP));
        item.setProjectedGapPercentage(candidate.projectedGapPercentage());
        List<String> reasons = new ArrayList<>(candidate.reasons());
        if (allocation.redistributedValue().signum() > 0) {
            reasons.add("Redistribuição do saldo: " + allocation.redistributedValue().toPlainString()
                    + " " + quote.currency() + ", sem ultrapassar o gap.");
        }
        item.setReasons(reasons);
        item.setQuoteProvider(quote.provider());
        item.setQuoteObservedAt(quote.observedAt());
        return item;
    }
}
