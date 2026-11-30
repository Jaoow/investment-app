package dev.jaoow.investmentapp.infrastructure.client;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.jaoow.cotatrack.api.provider.QuoteMetadata;
import dev.jaoow.cotatrack.api.requests.quotes.model.Quote;
import dev.jaoow.investmentapp.application.exception.InvalidTickerException;
import dev.jaoow.investmentapp.application.exception.MarketDataUnavailableException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Date;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class CotaTrackStocksProviderTests {
    private MockRestServiceServer server;
    private CotaTrackStocksProvider provider;

    @BeforeEach
    void setUp() {
        RestTemplate restTemplate = new RestTemplate();
        server = MockRestServiceServer.createServer(restTemplate);
        provider = new CotaTrackStocksProvider(restTemplate, "http://localhost:9090",
                Clock.fixed(Instant.parse("2026-10-28T15:00:00Z"), ZoneOffset.UTC));
    }

    @Test
    void mapsStockQuotesAndPreservesCanonicalShareClassSymbols() {
        server.expect(requestTo("http://localhost:9090/api/stocks/BRK.B,AAPL"))
                .andRespond(withSuccess("""
                        {"results":[
                          {"symbol":"BRK.B","longName":"Berkshire Hathaway","currency":"USD","regularMarketPrice":505.12,
                           "regularMarketChangePercent":-1.25,"regularMarketTime":"2026-10-28T14:00:00.000Z"},
                          {"symbol":"AAPL","currency":"USD","regularMarketPrice":200,"regularMarketTime":1793196000000}],
                         "metadata":{
                           "BRK.B":{"market":"US","provider":"TWELVE_DATA","stale":false},
                           "AAPL":{"market":"US","provider":"TWELVE_DATA","stale":false}},
                         "errors":[]}
                        """, APPLICATION_JSON));

        var quotes = provider.getQuotes(List.of(" brk.b ", "aapl", "BRK.B"));

        assertEquals(2, quotes.size());
        assertEquals(new BigDecimal("505.12"), quotes.get("BRK.B").price());
        assertEquals(new BigDecimal("-1.25"), quotes.get("BRK.B").dailyChangePercent());
        assertEquals("Berkshire Hathaway", quotes.get("BRK.B").assetName());
        assertEquals("TWELVE_DATA", quotes.get("BRK.B").provider());
        assertEquals(Instant.parse("2026-10-28T14:00:00Z"), quotes.get("BRK.B").observedAt());
        assertEquals(Instant.parse("2026-10-28T15:00:00Z"), quotes.get("BRK.B").fetchedAt());
        assertEquals("USD", quotes.get("AAPL").currency());
        server.verify();
    }

    @Test
    void splitsLargeQuoteRequestsIntoProviderSizedBatches() throws Exception {
        List<String> symbols = IntStream.range(0, 51).mapToObj(i -> "A" + i).toList();
        List<String> first = symbols.subList(0, 50);
        server.expect(requestTo("http://localhost:9090/api/stocks/" + String.join(",", first)))
                .andRespond(withSuccess(quoteResponse(first), APPLICATION_JSON));
        server.expect(requestTo("http://localhost:9090/api/stocks/A50"))
                .andRespond(withSuccess(quoteResponse(List.of("A50")), APPLICATION_JSON));

        assertEquals(51, provider.getQuotes(symbols).size());
        server.verify();
    }

    @Test
    void acceptsSerializedCotaTrackLibraryQuoteAndMetadata() throws Exception {
        Quote quote = Quote.builder().symbol("AAPL").currency("USD").regularMarketPrice(200.5)
                .regularMarketTime(Date.from(Instant.parse("2026-10-28T14:00:00Z"))).build();
        QuoteMetadata metadata = QuoteMetadata.builder().market("US").provider("TWELVE_DATA").stale(false).build();
        String body = new ObjectMapper().writeValueAsString(Map.of("results", List.of(quote),
                "metadata", Map.of("AAPL", metadata), "errors", List.of()));
        server.expect(requestTo("http://localhost:9090/api/stocks/AAPL"))
                .andRespond(withSuccess(body, APPLICATION_JSON));

        assertEquals(Instant.parse("2026-10-28T14:00:00Z"), provider.getQuotes(List.of("AAPL")).get("AAPL").observedAt());
        server.verify();
    }

    @Test
    void returnsSearchPaginationAndExplicitQuoteErrorsWithoutDiscardingCatalog() {
        server.expect(requestTo("http://localhost:9090/api/stocks/list?search=BRK%26co&limit=2&page=1&includeQuotes=false"))
                .andRespond(withSuccess("""
                        {"results":[{"name":"BRK.B","longName":"Berkshire","currency":"USD","type":"common"}],
                         "hasNextPage":true,
                         "errors":[{"symbol":"BRK.B","operation":"quote","status":503,"message":"unavailable"}]}
                        """, APPLICATION_JSON));

        var result = provider.search("BRK&co", 1, 2);

        assertEquals("BRK.B", result.tickers().getFirst().getSymbol());
        assertEquals("Berkshire", result.tickers().getFirst().getLongName());
        assertEquals("EQUITIES", result.tickers().getFirst().getCategory());
        assertTrue(result.hasNextPage());
        assertEquals(503, result.issues().getFirst().status());
        server.verify();
    }

    @Test
    void rejectsPartialQuoteResponseInsteadOfReturningIncompleteValuation() {
        server.expect(requestTo("http://localhost:9090/api/stocks/AAPL,MSFT"))
                .andRespond(withSuccess("""
                        {"results":[{"symbol":"AAPL","currency":"USD","regularMarketPrice":200,"regularMarketTime":1793196000000}],
                         "metadata":{"AAPL":{"market":"US","provider":"TWELVE_DATA","stale":false}},
                         "errors":[{"symbol":"MSFT","operation":"quote","status":503,"message":"unavailable"}]}
                        """, APPLICATION_JSON));

        assertThrows(MarketDataUnavailableException.class, () -> provider.getQuotes(List.of("AAPL", "MSFT")));
        server.verify();
    }

    @Test
    void rejectsStaleOrWrongMarketAndCurrencyQuotes() {
        for (String invalid : List.of(
                quote("US", "USD", "true"), quote("BR", "USD", "false"),
                quote("US", "BRL", "false"), quote("US", "USD", "null"))) {
            server.expect(requestTo("http://localhost:9090/api/stocks/AAPL"))
                    .andRespond(withSuccess(invalid, APPLICATION_JSON));
        }
        for (int i = 0; i < 4; i++) {
            assertThrows(MarketDataUnavailableException.class, () -> provider.getQuotes(List.of("AAPL")));
        }
        server.verify();
    }

    @Test
    void surfacesUpstreamUnavailability() {
        server.expect(requestTo("http://localhost:9090/api/stocks/AAPL"))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        assertThrows(MarketDataUnavailableException.class, () -> provider.getQuotes(List.of("AAPL")));
        server.verify();
    }

    @Test
    void validatesInputsAndAvoidsCallingProviderForEmptyBatch() {
        assertTrue(provider.getQuotes(List.of()).isEmpty());
        assertThrows(InvalidTickerException.class, () -> provider.getQuotes(List.of("PETR4.SA")));
        assertThrows(InvalidTickerException.class, () -> provider.getQuotes(List.of("AAPL/other")));
        assertThrows(IllegalArgumentException.class, () -> provider.search("AAPL", -1, 20));
        assertThrows(IllegalArgumentException.class, () -> provider.search("AAPL", 0, 51));
        assertThrows(IllegalArgumentException.class, () -> new CotaTrackStocksProvider(
                new RestTemplate(), "http://user:password@localhost", Clock.systemUTC()));
        server.verify();
    }

    @Test
    void rejectsMissingSearchPayload() {
        server.expect(requestTo("http://localhost:9090/api/stocks/list?search=AAPL&limit=20&page=0&includeQuotes=false"))
                .andRespond(withSuccess("{\"results\":[],\"hasNextPage\":false}", APPLICATION_JSON));
        assertThrows(MarketDataUnavailableException.class, () -> provider.search("AAPL", 0, 20));
        server.verify();
    }

    @Test
    void rejectsWrongMarketCatalogInstruments() {
        server.expect(requestTo("http://localhost:9090/api/stocks/list?search=PETR&limit=20&page=0&includeQuotes=false"))
                .andRespond(withSuccess("""
                        {"results":[{"name":"PETR4.SA","currency":"USD","type":"common"}],
                         "hasNextPage":false,"errors":[]}
                        """, APPLICATION_JSON));
        assertThrows(MarketDataUnavailableException.class, () -> provider.search("PETR", 0, 20));
        server.verify();
    }

    private static String quote(String market, String currency, String stale) {
        return """
                {"results":[{"symbol":"AAPL","currency":"%s","regularMarketPrice":200,"regularMarketTime":1793196000000}],
                 "metadata":{"AAPL":{"market":"%s","provider":"TWELVE_DATA","stale":%s}},"errors":[]}
                """.formatted(currency, market, stale);
    }

    private static String quoteResponse(List<String> symbols) throws Exception {
        var quotes = symbols.stream().map(symbol -> Map.of("symbol", symbol, "currency", "USD",
                "regularMarketPrice", 1, "regularMarketTime", 1793196000000L)).toList();
        var metadata = symbols.stream().collect(java.util.stream.Collectors.toMap(symbol -> symbol,
                symbol -> Map.of("market", "US", "provider", "TWELVE_DATA", "stale", false)));
        return new ObjectMapper().writeValueAsString(Map.of("results", quotes, "metadata", metadata, "errors", List.of()));
    }
}
