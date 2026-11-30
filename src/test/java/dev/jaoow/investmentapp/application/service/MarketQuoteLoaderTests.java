package dev.jaoow.investmentapp.application.service;

import dev.jaoow.investmentapp.application.exception.MarketDataUnavailableException;
import dev.jaoow.investmentapp.application.model.MarketQuote;
import dev.jaoow.investmentapp.domain.entity.InvestmentMarket;
import dev.jaoow.investmentapp.domain.repository.InvestmentMarketRepository;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MarketQuoteLoaderTests {

    private static final Instant NOW = Instant.parse("2026-10-02T12:00:00Z");

    private final MarketQuoteProvider provider = mock(MarketQuoteProvider.class);
    private final MarketQuoteLoader loader = new MarketQuoteLoader(provider,
            new MarketQuoteFreshness(Clock.fixed(NOW, ZoneOffset.UTC), Duration.ofMinutes(15)),
            new MarketDataProviders(List.of()), mock(InvestmentMarketRepository.class));

    @Test
    void fetchesDistinctSymbolsWithASingleBatchRequest() {
        when(provider.getQuotes(List.of("ABC", "DEF"))).thenReturn(Map.of(
                "ABC", quote("ABC", NOW), "DEF", quote("DEF", NOW)));

        Map<String, MarketQuote> quotes = loader.loadFresh(List.of("DEF", "ABC", "DEF"));

        assertEquals(Set.of("ABC", "DEF"), quotes.keySet());
        verify(provider, times(1)).getQuotes(List.of("ABC", "DEF"));
        verify(provider, never()).getQuote(anyString());
    }

    @Test
    void failsWhenTheBatchOmitsARequestedSymbol() {
        when(provider.getQuotes(List.of("ABC", "DEF"))).thenReturn(Map.of("ABC", quote("ABC", NOW)));

        assertThrows(MarketDataUnavailableException.class, () -> loader.loadFresh(Set.of("ABC", "DEF")));
    }

    @Test
    void rejectsStaleQuotesReturnedByTheBatch() {
        when(provider.getQuotes(List.of("ABC"))).thenReturn(Map.of("ABC", quote("ABC", NOW.minusSeconds(3600))));

        assertThrows(MarketDataUnavailableException.class, () -> loader.loadFresh(List.of("ABC")));
    }

    @Test
    void skipsTheProviderWhenNothingIsRequested() {
        assertEquals(Map.of(), loader.loadFresh(List.of()));
        verify(provider, never()).getQuotes(org.mockito.ArgumentMatchers.anyList());
    }

    @Test
    void routesForeignQuotesByMarketAndRejectsCrossCurrencyResults() {
        MarketDataProvider foreignProvider = mock(MarketDataProvider.class);
        when(foreignProvider.marketCode()).thenReturn("US");
        InvestmentMarketRepository markets = mock(InvestmentMarketRepository.class);
        InvestmentMarket market = new InvestmentMarket();
        market.setCode("US");
        market.setCurrencyCode("USD");
        when(markets.findById("US")).thenReturn(Optional.of(market));
        MarketQuoteLoader routed = new MarketQuoteLoader(provider,
                new MarketQuoteFreshness(Clock.fixed(NOW, ZoneOffset.UTC), Duration.ofMinutes(15)),
                new MarketDataProviders(List.of(foreignProvider)), markets);
        MarketQuote usd = new MarketQuote("ABC", "ABC", new BigDecimal("10"), "USD", null, NOW, NOW, "foreign");
        when(foreignProvider.getQuotes(List.of("ABC"))).thenReturn(Map.of("ABC", usd), Map.of("ABC", quote("ABC", NOW)));

        assertEquals("USD", routed.loadFreshForMarket("US", List.of("ABC")).get("ABC").currency());
        assertThrows(MarketDataUnavailableException.class, () -> routed.loadFreshForMarket("US", List.of("ABC")));
        verify(provider, never()).getQuotes(org.mockito.ArgumentMatchers.anyList());
    }

    @Test
    void doesNotFallBackToBrazilForAnUnconfiguredMarket() {
        InvestmentMarketRepository markets = mock(InvestmentMarketRepository.class);
        InvestmentMarket market = new InvestmentMarket();
        market.setCode("US");
        market.setCurrencyCode("USD");
        when(markets.findById("US")).thenReturn(Optional.of(market));
        MarketQuoteLoader routed = new MarketQuoteLoader(provider,
                new MarketQuoteFreshness(Clock.fixed(NOW, ZoneOffset.UTC), Duration.ofMinutes(15)),
                new MarketDataProviders(List.of()), markets);
        assertThrows(MarketDataUnavailableException.class, () -> routed.loadFreshForMarket("US", List.of("ABC")));
        verify(provider, never()).getQuotes(org.mockito.ArgumentMatchers.anyList());
    }

    @Test
    void allowsDatedReferencesWithoutRelaxingRecommendationFreshness() {
        MarketDataProvider foreignProvider = mock(MarketDataProvider.class);
        when(foreignProvider.marketCode()).thenReturn("US");
        InvestmentMarketRepository markets = mock(InvestmentMarketRepository.class);
        InvestmentMarket market = new InvestmentMarket();
        market.setCode("US");
        market.setCurrencyCode("USD");
        when(markets.findById("US")).thenReturn(Optional.of(market));
        MarketQuoteLoader routed = new MarketQuoteLoader(provider,
                new MarketQuoteFreshness(Clock.fixed(NOW, ZoneOffset.UTC), Duration.ofHours(24), Duration.ofDays(7)),
                new MarketDataProviders(List.of(foreignProvider)), markets);
        MarketQuote reference = new MarketQuote("ABC", "ABC", BigDecimal.TEN, "USD", null,
                NOW.minus(Duration.ofDays(7)), NOW, "foreign");
        MarketQuote tooOld = new MarketQuote("ABC", "ABC", BigDecimal.TEN, "USD", null,
                NOW.minus(Duration.ofDays(7)).minusSeconds(1), NOW, "foreign");
        when(foreignProvider.getQuotes(List.of("ABC"))).thenReturn(Map.of("ABC", reference),
                Map.of("ABC", reference), Map.of("ABC", tooOld));
        assertEquals(reference, routed.loadReferenceForMarket("US", List.of("ABC")).get("ABC"));
        assertThrows(MarketDataUnavailableException.class, () -> routed.loadFreshForMarket("US", List.of("ABC")));
        assertThrows(MarketDataUnavailableException.class, () -> routed.loadReferenceForMarket("US", List.of("ABC")));
    }

    private MarketQuote quote(String ticker, Instant observedAt) {
        return new MarketQuote(ticker, ticker, new BigDecimal("10"), "BRL", BigDecimal.ZERO, observedAt, observedAt, "test");
    }
}
