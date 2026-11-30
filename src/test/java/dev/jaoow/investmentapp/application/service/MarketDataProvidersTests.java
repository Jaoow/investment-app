package dev.jaoow.investmentapp.application.service;

import dev.jaoow.investmentapp.application.exception.MarketDataUnavailableException;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class MarketDataProvidersTests {
    @Test
    void selectsProviderByNormalizedMarketAndRejectsUnconfiguredMarket() {
        MarketDataProvider provider = mock(MarketDataProvider.class);
        when(provider.marketCode()).thenReturn("US");
        var registry = new MarketDataProviders(List.of(provider));

        assertSame(provider, registry.forMarket(" us "));
        assertThrows(MarketDataUnavailableException.class, () -> registry.forMarket("BR"));
        assertThrows(IllegalArgumentException.class, () -> registry.forMarket(null));
    }

    @Test
    void rejectsAmbiguousProvidersInsteadOfSelectingOneArbitrarily() {
        MarketDataProvider first = mock(MarketDataProvider.class);
        MarketDataProvider second = mock(MarketDataProvider.class);
        when(first.marketCode()).thenReturn("US");
        when(second.marketCode()).thenReturn("us");
        assertThrows(IllegalStateException.class, () -> new MarketDataProviders(List.of(first, second)));
    }
}
