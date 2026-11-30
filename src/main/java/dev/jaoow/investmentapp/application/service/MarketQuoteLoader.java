package dev.jaoow.investmentapp.application.service;

import dev.jaoow.investmentapp.application.exception.MarketDataUnavailableException;
import dev.jaoow.investmentapp.application.model.MarketQuote;
import dev.jaoow.investmentapp.domain.repository.InvestmentMarketRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Loads every quote a use case needs with one batch request and enforces freshness on each of them. */
@Slf4j
@Component
public class MarketQuoteLoader {

    private final MarketQuoteProvider marketQuoteProvider;
    private final MarketQuoteFreshness marketQuoteFreshness;
    private final MarketDataProviders marketDataProviders;
    private final InvestmentMarketRepository marketRepository;

    public MarketQuoteLoader(MarketQuoteProvider marketQuoteProvider, MarketQuoteFreshness marketQuoteFreshness,
                             MarketDataProviders marketDataProviders, InvestmentMarketRepository marketRepository) {
        this.marketQuoteProvider = Objects.requireNonNull(marketQuoteProvider);
        this.marketQuoteFreshness = Objects.requireNonNull(marketQuoteFreshness);
        this.marketDataProviders = Objects.requireNonNull(marketDataProviders);
        this.marketRepository = Objects.requireNonNull(marketRepository);
    }

    public Map<String, MarketQuote> loadFresh(Collection<String> tickerSymbols) {
        return load(tickerSymbols, marketQuoteProvider::getQuotes, null, false);
    }

    public Map<String, MarketQuote> loadFreshForMarket(String marketCode, Collection<String> tickerSymbols) {
        if ("BR".equals(marketCode)) {
            return loadFresh(tickerSymbols);
        }
        if (marketCode == null || marketCode.isBlank()) {
            throw new MarketDataUnavailableException("A configured market is required for market quotes.");
        }
        var market = marketRepository.findById(marketCode)
                .orElseThrow(() -> new MarketDataUnavailableException("Unknown market " + marketCode + "."));
        var provider = marketDataProviders.forMarket(marketCode);
        return load(tickerSymbols, provider::getQuotes, market.getCurrencyCode(), false);
    }

    public Map<String, MarketQuote> loadReferenceForMarket(String marketCode, Collection<String> tickerSymbols) {
        if (marketCode == null || marketCode.isBlank() || "BR".equals(marketCode)) {
            throw new MarketDataUnavailableException("A configured foreign market is required for reference quotes.");
        }
        var market = marketRepository.findById(marketCode)
                .orElseThrow(() -> new MarketDataUnavailableException("Unknown market " + marketCode + "."));
        var provider = marketDataProviders.forMarket(marketCode);
        return load(tickerSymbols, provider::getQuotes, market.getCurrencyCode(), true);
    }

    private Map<String, MarketQuote> load(Collection<String> tickerSymbols,
                                           java.util.function.Function<List<String>, Map<String, MarketQuote>> fetch,
                                           String expectedCurrency, boolean reference) {
        List<String> symbols = tickerSymbols.stream().filter(Objects::nonNull).distinct().sorted().toList();
        if (symbols.isEmpty()) return Map.of();

        long startedAt = System.nanoTime();
        Map<String, MarketQuote> fetched = fetch.apply(symbols);
        Map<String, MarketQuote> quotes = new LinkedHashMap<>();
        for (String symbol : symbols) {
            MarketQuote quote = fetched == null ? null : fetched.get(symbol);
            if (quote == null) {
                throw new MarketDataUnavailableException("Quote not found in provider response for " + symbol + ".");
            }
            if (expectedCurrency != null && !expectedCurrency.equals(quote.currency())) {
                throw new MarketDataUnavailableException("Quote currency does not match market for " + symbol + ".");
            }
            quotes.put(symbol, reference ? marketQuoteFreshness.requireReference(quote)
                    : marketQuoteFreshness.requireFresh(quote));
        }
        log.info("Market quotes loaded in batch: symbols={} durationMs={}",
                symbols.size(), (System.nanoTime() - startedAt) / 1_000_000);
        return quotes;
    }
}
