package dev.jaoow.investmentapp.application.service;

import dev.jaoow.investmentapp.application.dto.request.AssetMovementRequest;
import dev.jaoow.investmentapp.application.dto.response.AssetMovementResponse;
import dev.jaoow.investmentapp.application.dto.response.MarketPortfolioOverview;
import dev.jaoow.investmentapp.application.dto.request.MarketAssetSettingsRequest;
import dev.jaoow.investmentapp.application.dto.response.MarketAssetSettingsResponse;
import dev.jaoow.investmentapp.application.exception.InvalidPortfolioPositionException;
import dev.jaoow.investmentapp.application.exception.InvalidTickerException;
import dev.jaoow.investmentapp.application.exception.AssetMovementNotFoundException;
import dev.jaoow.investmentapp.application.exception.MarketDataUnavailableException;
import dev.jaoow.investmentapp.application.exception.PortfolioNotFoundException;
import dev.jaoow.investmentapp.application.model.MarketSearchPage;
import dev.jaoow.investmentapp.application.service.movement.PositionLedger;
import dev.jaoow.investmentapp.domain.entity.AssetMovement;
import dev.jaoow.investmentapp.domain.entity.MarketPortfolioAsset;
import dev.jaoow.investmentapp.domain.entity.MarketPortfolioAssetId;
import dev.jaoow.investmentapp.domain.entity.Portfolio;
import dev.jaoow.investmentapp.domain.model.MovementType;
import dev.jaoow.investmentapp.domain.repository.AssetMovementRepository;
import dev.jaoow.investmentapp.domain.repository.InvestmentMarketRepository;
import dev.jaoow.investmentapp.domain.repository.MarketPortfolioAssetRepository;
import dev.jaoow.investmentapp.domain.repository.PortfolioRepository;
import org.modelmapper.ModelMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PagedModel;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;
import java.util.HashSet;
import java.util.stream.Collectors;

@Service
@Slf4j
public class MarketPortfolioService {
    private final PortfolioRepository portfolios;
    private final InvestmentMarketRepository markets;
    private final MarketPortfolioAssetRepository assets;
    private final AssetMovementRepository movements;
    private final PositionLedger ledger;
    private final MarketDataProviders providers;
    private final MarketQuoteLoader quotes;
    private final ModelMapper mapper;

    public MarketPortfolioService(PortfolioRepository portfolios, InvestmentMarketRepository markets,
                                  MarketPortfolioAssetRepository assets, AssetMovementRepository movements,
                                  PositionLedger ledger, MarketDataProviders providers, MarketQuoteLoader quotes,
                                  ModelMapper mapper) {
        this.portfolios = portfolios;
        this.markets = markets;
        this.assets = assets;
        this.movements = movements;
        this.ledger = ledger;
        this.providers = providers;
        this.quotes = quotes;
        this.mapper = mapper;
    }

    @Transactional
    @PreAuthorize("hasRole('USER') and @portfolioSecurity.isOwner(#portfolioId, authentication)")
    public Long openMarket(Long portfolioId, String marketCode) {
        Portfolio selected = portfolios.findById(portfolioId)
                .orElseThrow(() -> new PortfolioNotFoundException(portfolioId));
        Long rootId = selected.getParentPortfolioId() == null ? selected.getId() : selected.getParentPortfolioId();
        Portfolio root = ledger.lock(rootId);
        selected = rootId.equals(portfolioId) ? root : ledger.lock(portfolioId);
        if (root.getParentPortfolioId() != null || !root.getUser().getId().equals(selected.getUser().getId())) {
            throw new InvalidPortfolioPositionException("Carteira de mercado inválida.");
        }
        String code = marketCode.trim().toUpperCase(java.util.Locale.ROOT);
        if (code.equals(root.getMarketCode())) return rootId;
        markets.findById(code).orElseThrow(() -> new MarketDataUnavailableException("Mercado não cadastrado: " + code));
        var existing = portfolios.findByParentPortfolioIdAndMarketCode(rootId, code);
        if (existing.isPresent()) return existing.get().getId();
        providers.forMarket(code);
        Portfolio child = new Portfolio();
        child.setName(root.getName());
        child.setUser(root.getUser());
        child.setParentPortfolioId(rootId);
        child.setMarketCode(code);
        return portfolios.saveAndFlush(child).getId();
    }

    @Transactional(readOnly = true)
    @PreAuthorize("hasRole('USER') and @portfolioSecurity.isOwner(#portfolioId, authentication)")
    public MarketSearchPage search(Long portfolioId, String query, int page, int size) {
        Portfolio portfolio = foreignPortfolio(portfolioId);
        if (query == null || query.trim().length() < 1 || query.length() > 80 || page < 0 || size < 1 || size > 50) {
            throw new InvalidTickerException("Busca ou paginação inválida.");
        }
        return providers.forMarket(portfolio.getMarketCode()).search(query, page, size);
    }

    @Transactional(readOnly = true)
    @PreAuthorize("hasRole('USER') and @portfolioSecurity.isOwner(#portfolioId, authentication)")
    public List<MarketAssetSettingsResponse> settings(Long portfolioId) {
        foreignPortfolio(portfolioId);
        return assetSettings(portfolioId);
    }

    @Transactional
    @PreAuthorize("hasRole('USER') and @portfolioSecurity.isOwner(#portfolioId, authentication)")
    public List<MarketAssetSettingsResponse> saveSettings(Long portfolioId, MarketAssetSettingsRequest request) {
        Portfolio portfolio = ledger.lock(portfolioId);
        requireForeign(portfolio);
        var seen = new HashSet<String>();
        BigDecimal total = BigDecimal.ZERO;
        var normalized = new java.util.LinkedHashMap<String, MarketAssetSettingsRequest.Asset>();
        for (var item : request.assets()) {
            String symbol = normalizeSymbol(portfolio, item.symbol());
            if (!seen.add(symbol)) throw new InvalidPortfolioPositionException("Ativo duplicado: " + symbol);
            total = total.add(item.targetPercentage());
            normalized.put(symbol, item);
        }
        List<MarketPortfolioAsset> existing = assets.findAllByIdPortfolioId(portfolioId);
        for (MarketPortfolioAsset asset : existing) {
            if (!seen.contains(asset.getId().getSymbol())) {
                total = total.add(asset.getTargetPercentage());
            }
        }
        if (total.compareTo(BigDecimal.valueOf(100)) > 0) {
            throw new InvalidPortfolioPositionException("A soma das metas não pode ultrapassar 100%.");
        }
        var bySymbol = existing.stream().collect(Collectors.toMap(asset -> asset.getId().getSymbol(), asset -> asset));
        for (var item : normalized.entrySet()) {
            MarketPortfolioAsset asset = bySymbol.get(item.getKey());
            if (asset == null) {
                asset = registerAsset(portfolio, item.getKey());
                bySymbol.put(item.getKey(), asset);
            }
            asset.setTargetPercentage(item.getValue().targetPercentage());
            asset.setPriceCeiling(item.getValue().priceCeiling());
            asset.setContributionEnabled(item.getValue().contributionEnabled());
        }
        assets.saveAll(bySymbol.values());
        assets.flush();
        return assetSettings(portfolioId);
    }

    private List<MarketAssetSettingsResponse> assetSettings(Long portfolioId) {
        return assets.findAllByIdPortfolioId(portfolioId).stream()
                .sorted(java.util.Comparator.comparing(asset -> asset.getId().getSymbol()))
                .map(asset -> new MarketAssetSettingsResponse(asset.getId().getSymbol(), asset.getName(),
                        asset.getTargetPercentage(), asset.getPriceCeiling(), asset.isContributionEnabled()))
                .toList();
    }

    @Transactional(readOnly = true)
    @PreAuthorize("hasRole('USER') and @portfolioSecurity.isOwner(#portfolioId, authentication)")
    public MarketPortfolioOverview overview(Long portfolioId) {
        Portfolio portfolio = foreignPortfolio(portfolioId);
        var market = markets.findById(portfolio.getMarketCode())
                .orElseThrow(() -> new MarketDataUnavailableException("Mercado não encontrado."));
        var positions = ledger.consolidate(ledger.history(portfolioId));
        Map<String, dev.jaoow.investmentapp.application.model.MarketQuote> liveQuotes;
        String quoteError = null;
        try {
            liveQuotes = quotes.loadReferenceForMarket(portfolio.getMarketCode(),
                    positions.stream().map(position -> position.getTickerSymbol()).toList());
        } catch (MarketDataUnavailableException ex) {
            log.warn("Reference quotes unavailable for market {}: {}", portfolio.getMarketCode(), ex.getMessage());
            liveQuotes = Map.of();
            quoteError = "Cotações indisponíveis. O valor atual e o resultado não podem ser calculados.";
        }
        Map<String, dev.jaoow.investmentapp.application.model.MarketQuote> availableQuotes = liveQuotes;
        Map<String, String> names = assets.findAllByIdPortfolioId(portfolioId).stream()
                .collect(Collectors.toMap(asset -> asset.getId().getSymbol(), MarketPortfolioAsset::getName));
        List<MarketPortfolioOverview.Position> mapped = positions.stream().map(position -> {
            String symbol = position.getTickerSymbol();
            var quote = availableQuotes.get(symbol);
            String name = names.get(symbol);
            if (name == null) {
                throw new MarketDataUnavailableException("Dados do ativo indisponíveis: " + symbol);
            }
            BigDecimal invested = position.getInvestedAmount();
            BigDecimal value = quote == null ? null : position.getTotalQuantity().multiply(quote.price());
            return new MarketPortfolioOverview.Position(symbol, name, position.getTotalQuantity(),
                    invested.divide(position.getTotalQuantity(), 8, RoundingMode.HALF_UP),
                    invested, quote == null ? null : quote.price(), value,
                    value == null ? null : value.subtract(invested),
                    quote == null ? null : quote.observedAt(), quote == null ? null : quote.provider());
        }).sorted(java.util.Comparator.comparing(MarketPortfolioOverview.Position::symbol)).toList();
        BigDecimal invested = mapped.stream().map(MarketPortfolioOverview.Position::invested)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal value = quoteError == null ? mapped.stream().map(MarketPortfolioOverview.Position::value)
                .reduce(BigDecimal.ZERO, BigDecimal::add) : null;
        return new MarketPortfolioOverview(portfolioId, market.getCode(), market.getCurrencyCode(), invested,
                value, value == null ? null : value.subtract(invested), mapped, quoteError);
    }

    @Transactional
    @PreAuthorize("hasRole('USER') and @portfolioSecurity.isOwner(#portfolioId, authentication)")
    public AssetMovementResponse createMovement(Long portfolioId, AssetMovementRequest request) {
        Portfolio portfolio = ledger.lock(portfolioId);
        requireForeign(portfolio);
        AssetMovement movement = prepareMovement(portfolio, request);
        ledger.validateAppend(ledger.history(portfolioId), List.of(movement));
        movement = movements.save(movement);
        ledger.advance(portfolio);
        return mapper.map(movement, AssetMovementResponse.class);
    }

    @Transactional
    @PreAuthorize("hasRole('USER') and @portfolioSecurity.isOwner(#portfolioId, authentication)")
    public AssetMovementResponse updateMovement(Long portfolioId, Long movementId, AssetMovementRequest request) {
        Portfolio portfolio = ledger.lock(portfolioId);
        requireForeign(portfolio);
        List<AssetMovement> history = ledger.history(portfolioId);
        ledger.requireMutableHistory(history);
        AssetMovement existing = history.stream().filter(item -> item.getId().equals(movementId))
                .findFirst().orElseThrow(() -> new AssetMovementNotFoundException(movementId));
        AssetMovement updated = prepareMovement(portfolio, request);
        updated.setId(existing.getId());
        ledger.validateAppend(history.stream().filter(item -> !item.getId().equals(movementId)).toList(),
                List.of(updated));
        existing.setTickerSymbol(updated.getTickerSymbol());
        existing.setType(updated.getType());
        existing.setDate(updated.getDate());
        existing.setQuantity(updated.getQuantity());
        existing.setPrice(updated.getPrice());
        existing.setOperationCost(updated.getOperationCost());
        ledger.advance(portfolio);
        return mapper.map(existing, AssetMovementResponse.class);
    }

    private AssetMovement prepareMovement(Portfolio portfolio, AssetMovementRequest request) {
        String symbol = normalizeSymbol(portfolio, request.getTickerSymbol());
        if (request.getType() != MovementType.BUY && request.getType() != MovementType.SELL) {
            throw new InvalidPortfolioPositionException("Apenas compras e vendas são permitidas.");
        }
        if (request.getQuantity().stripTrailingZeros().scale() > 8
                || request.getPrice().stripTrailingZeros().scale() > 4
                || (request.getOperationCost() != null && request.getOperationCost().stripTrailingZeros().scale() > 4)
                || request.getQuantity().compareTo(BigDecimal.TEN.pow(30)) >= 0
                || request.getPrice().compareTo(BigDecimal.TEN.pow(15)) >= 0
                || (request.getOperationCost() != null && request.getOperationCost().compareTo(BigDecimal.TEN.pow(15)) >= 0)) {
            throw new InvalidPortfolioPositionException("Quantidade aceita até 8 casas decimais; preço e custos, até 4.");
        }
        var id = new MarketPortfolioAssetId(portfolio.getId(), symbol);
        if (!assets.existsById(id)) {
            if (request.getType() != MovementType.BUY) {
                throw new InvalidTickerException("Ativo não encontrado nesta carteira: " + symbol);
            }
            registerAsset(portfolio, symbol);
        }
        AssetMovement movement = new AssetMovement();
        movement.setPortfolio(portfolio);
        movement.setTickerSymbol(symbol);
        movement.setType(request.getType());
        movement.setDate(request.getDate());
        movement.setQuantity(request.getQuantity());
        movement.setPrice(request.getPrice());
        movement.setOperationCost(request.getOperationCost());
        return movement;
    }

    private String normalizeSymbol(Portfolio portfolio, String rawSymbol) {
        String candidate = rawSymbol.trim().toUpperCase(java.util.Locale.ROOT);
        if (assets.existsById(new MarketPortfolioAssetId(portfolio.getId(), candidate))) {
            return candidate;
        }
        return providers.forMarket(portfolio.getMarketCode()).normalizeSymbol(rawSymbol);
    }

    private MarketPortfolioAsset registerAsset(Portfolio portfolio, String symbol) {
        var quote = quotes.loadReferenceForMarket(portfolio.getMarketCode(), List.of(symbol)).get(symbol);
        if (quote.assetName() == null || quote.assetName().isBlank() || quote.assetName().length() > 255) {
            throw new MarketDataUnavailableException("Nome do ativo indisponível: " + symbol);
        }
        MarketPortfolioAsset asset = new MarketPortfolioAsset();
        asset.setId(new MarketPortfolioAssetId(portfolio.getId(), symbol));
        asset.setName(quote.assetName());
        return assets.save(asset);
    }

    @Transactional(readOnly = true)
    @PreAuthorize("hasRole('USER') and @portfolioSecurity.isOwner(#portfolioId, authentication)")
    public PagedModel<AssetMovementResponse> listMovements(Long portfolioId, int page) {
        Portfolio portfolio = foreignPortfolio(portfolioId);
        if (page < 0) throw new InvalidPortfolioPositionException("Página inválida.");
        return new PagedModel<>(movements.findAllByPortfolio(portfolio,
                PageRequest.of(page, 25, Sort.by(Sort.Order.desc("date"), Sort.Order.desc("id"))))
                .map(movement -> mapper.map(movement, AssetMovementResponse.class)));
    }

    @Transactional
    @PreAuthorize("hasRole('USER') and @portfolioSecurity.isOwner(#portfolioId, authentication)")
    public void deleteMovement(Long portfolioId, Long movementId) {
        Portfolio portfolio = ledger.lock(portfolioId);
        requireForeign(portfolio);
        List<AssetMovement> history = ledger.history(portfolioId);
        ledger.requireMutableHistory(history);
        AssetMovement movement = history.stream().filter(item -> item.getId().equals(movementId))
                .findFirst().orElseThrow(() -> new AssetMovementNotFoundException(movementId));
        ledger.consolidate(history.stream().filter(item -> !item.getId().equals(movementId)).toList());
        portfolio.getAssetMovements().removeIf(item -> item.getId().equals(movementId));
        movements.delete(movement);
        ledger.advance(portfolio);
    }

    private Portfolio foreignPortfolio(Long id) {
        Portfolio portfolio = portfolios.findById(id).orElseThrow(() -> new PortfolioNotFoundException(id));
        requireForeign(portfolio);
        return portfolio;
    }

    private void requireForeign(Portfolio portfolio) {
        if (portfolio.getParentPortfolioId() == null) {
            throw new InvalidPortfolioPositionException("Use os endpoints existentes para a carteira principal.");
        }
    }
}
