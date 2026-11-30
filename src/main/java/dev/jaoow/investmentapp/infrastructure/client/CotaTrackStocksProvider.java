package dev.jaoow.investmentapp.infrastructure.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import dev.jaoow.cotatrack.api.classification.AssetMarket;
import dev.jaoow.investmentapp.application.exception.InvalidTickerException;
import dev.jaoow.investmentapp.application.exception.MarketDataUnavailableException;
import dev.jaoow.investmentapp.application.model.MarketDataIssue;
import dev.jaoow.investmentapp.application.model.MarketQuote;
import dev.jaoow.investmentapp.application.model.MarketSearchPage;
import dev.jaoow.investmentapp.application.model.MarketTicker;
import dev.jaoow.investmentapp.application.service.MarketDataProvider;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import java.math.BigDecimal;
import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Component
@ConditionalOnProperty(name = "investize.market-data.cotatrack-stocks.enabled", havingValue = "true")
public class CotaTrackStocksProvider implements MarketDataProvider {
    private static final int MAX_BATCH_SIZE = 50;
    private static final String MARKET = "US";
    private static final String CURRENCY = "USD";

    private final RestTemplate restTemplate;
    private final URI baseUri;
    private final Clock clock;

    public CotaTrackStocksProvider(RestTemplate restTemplate,
                                  @Value("${investize.market-data.cotatrack-stocks.base-url}") String baseUrl,
                                  Clock clock) {
        URI uri = URI.create(baseUrl);
        if (!uri.isAbsolute() || uri.getHost() == null || uri.getUserInfo() != null
                || uri.getQuery() != null || uri.getFragment() != null
                || !("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()))) {
            throw new IllegalArgumentException("CotaTrack base URL must be an HTTP(S) URL without credentials, query or fragment.");
        }
        this.restTemplate = restTemplate;
        this.baseUri = uri;
        this.clock = clock;
    }

    @Override
    public String marketCode() {
        return MARKET;
    }

    @Override
    public String normalizeSymbol(String symbol) {
        return normalize(symbol);
    }

    @Override
    public Map<String, MarketQuote> getQuotes(List<String> symbols) {
        if (symbols == null) {
            throw new IllegalArgumentException("Symbols are required.");
        }
        List<String> normalized = symbols.stream().map(CotaTrackStocksProvider::normalize).distinct().toList();
        Map<String, MarketQuote> quotes = new LinkedHashMap<>();
        for (int start = 0; start < normalized.size(); start += MAX_BATCH_SIZE) {
            List<String> batch = normalized.subList(start, Math.min(start + MAX_BATCH_SIZE, normalized.size()));
            URI uri = UriComponentsBuilder.fromUri(baseUri).pathSegment("api", "stocks", String.join(",", batch))
                    .build().encode().toUri();
            StocksResponse response = request(uri, StocksResponse.class);
            if (response.results() == null || response.metadata() == null || response.errors() == null) {
                throw unavailable("Invalid quote response.");
            }
            if (!response.errors().isEmpty()) {
                log.warn("CotaTrack stocks quote response contained {} errors", response.errors().size());
                throw unavailable("CotaTrack returned errors for one or more requested quotes.");
            }
            Map<String, StockQuote> bySymbol = new LinkedHashMap<>();
            for (StockQuote quote : response.results()) {
                if (quote == null || quote.symbol() == null || !batch.contains(quote.symbol())
                        || bySymbol.putIfAbsent(quote.symbol(), quote) != null) {
                    throw unavailable("CotaTrack returned an unexpected or duplicate quote.");
                }
            }
            Instant fetchedAt = clock.instant();
            for (String symbol : batch) {
                StockQuote quote = bySymbol.get(symbol);
                StockMetadata metadata = response.metadata().get(symbol);
                if (quote == null || metadata == null || !MARKET.equals(metadata.market())
                        || metadata.provider() == null || metadata.provider().isBlank()
                        || metadata.stale() == null || metadata.stale()
                        || quote.regularMarketPrice() == null || quote.regularMarketPrice().signum() <= 0
                        || !CURRENCY.equals(quote.currency()) || quote.regularMarketTime() == null) {
                    throw unavailable("CotaTrack returned an incomplete or stale quote for " + symbol + ".");
                }
                String name = quote.longName() != null && !quote.longName().isBlank() ? quote.longName()
                        : quote.shortName() != null && !quote.shortName().isBlank() ? quote.shortName() : symbol;
                quotes.put(symbol, new MarketQuote(symbol, name, quote.regularMarketPrice(), quote.currency(),
                        quote.regularMarketChangePercent(), quote.regularMarketTime().toInstant(), fetchedAt,
                        metadata.provider()));
            }
            log.info("CotaTrack stocks batch: requested={} returned={}", batch.size(), bySymbol.size());
        }
        return Map.copyOf(quotes);
    }

    @Override
    public MarketSearchPage search(String query, int page, int pageSize) {
        if (page < 0 || page == Integer.MAX_VALUE || pageSize < 1 || pageSize > MAX_BATCH_SIZE) {
            throw new IllegalArgumentException("Invalid market search pagination.");
        }
        URI uri = UriComponentsBuilder.fromUri(baseUri).pathSegment("api", "stocks", "list")
                .queryParam("search", "{search}").queryParam("limit", pageSize).queryParam("page", page)
                .queryParam("includeQuotes", false)
                .encode().buildAndExpand(query == null ? "" : query.trim()).toUri();
        StocksListResponse response = request(uri, StocksListResponse.class);
        if (response.results() == null || response.errors() == null || response.hasNextPage() == null) {
            throw unavailable("Invalid stock search response.");
        }
        List<MarketTicker> tickers = new ArrayList<>();
        for (StockInstrument instrument : response.results()) {
            if (instrument == null || instrument.name() == null || instrument.name().isBlank()
                    || !CURRENCY.equals(instrument.currency())
                    || !("common".equals(instrument.type()) || "preferred".equals(instrument.type()))) {
                throw unavailable("CotaTrack returned an incomplete stock instrument.");
            }
            try {
                if (!instrument.name().equals(AssetMarket.US.normalize(instrument.name()))) {
                    throw unavailable("CotaTrack returned a noncanonical stock symbol.");
                }
            } catch (IllegalArgumentException ex) {
                throw new MarketDataUnavailableException("CotaTrack returned an invalid stock symbol.", ex);
            }
            tickers.add(new MarketTicker(instrument.name(), instrument.name(), instrument.longName(),
                    "stock", instrument.type(), null, null, null, "EQUITIES", null));
        }
        if (response.errors().stream().anyMatch(java.util.Objects::isNull)) {
            throw unavailable("Invalid stock search error details.");
        }
        if (!response.errors().isEmpty()) {
            log.warn("CotaTrack stocks search returned {} quote errors", response.errors().size());
        }
        return new MarketSearchPage(tickers, response.hasNextPage(), response.errors());
    }

    private <T> T request(URI uri, Class<T> responseType) {
        try {
            T response = restTemplate.getForObject(uri, responseType);
            if (response == null) {
                throw unavailable("CotaTrack returned an empty response.");
            }
            return response;
        } catch (RestClientException ex) {
            log.warn("CotaTrack stocks request failed: {}", ex.getClass().getSimpleName());
            throw new MarketDataUnavailableException("CotaTrack stocks request failed.", ex);
        }
    }

    private static String normalize(String symbol) {
        try {
            return AssetMarket.US.normalize(symbol);
        } catch (IllegalArgumentException ex) {
            throw new InvalidTickerException("Invalid stock symbol.");
        }
    }

    private static MarketDataUnavailableException unavailable(String message) {
        return new MarketDataUnavailableException(message);
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record StocksResponse(List<StockQuote> results, Map<String, StockMetadata> metadata, List<MarketDataIssue> errors) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record StockQuote(String symbol, String currency, String shortName, String longName,
                      BigDecimal regularMarketPrice, BigDecimal regularMarketChangePercent, Date regularMarketTime) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record StockMetadata(String market, String provider, Boolean stale) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record StocksListResponse(List<StockInstrument> results, Boolean hasNextPage, List<MarketDataIssue> errors) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record StockInstrument(String name, String longName, String currency, String type) {
    }
}
