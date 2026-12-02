package dev.jaoow.investmentapp.application.service;

import dev.jaoow.investmentapp.application.exception.MarketDataUnavailableException;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Component
public class MarketDataProviders {
    private final Map<String, MarketDataProvider> providers;

    public MarketDataProviders(List<MarketDataProvider> providers) {
        Map<String, MarketDataProvider> byMarket = new HashMap<>();
        for (MarketDataProvider provider : providers) {
            String code = normalize(provider.marketCode());
            if (byMarket.putIfAbsent(code, provider) != null) {
                throw new IllegalStateException("Multiple market data providers configured for " + code + ".");
            }
        }
        this.providers = Map.copyOf(byMarket);
    }

    public MarketDataProvider forMarket(String marketCode) {
        String code = normalize(marketCode);
        MarketDataProvider provider = providers.get(code);
        if (provider == null) {
            throw new MarketDataUnavailableException("No market data provider configured for market " + code + ".");
        }
        return provider;
    }

    private static String normalize(String marketCode) {
        if (marketCode == null || marketCode.isBlank()) {
            throw new IllegalArgumentException("Market code is required.");
        }
        return marketCode.trim().toUpperCase(Locale.ROOT);
    }
}
