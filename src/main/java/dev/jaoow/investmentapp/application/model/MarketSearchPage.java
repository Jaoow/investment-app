package dev.jaoow.investmentapp.application.model;

import java.util.List;

public record MarketSearchPage(
        List<MarketTicker> tickers,
        boolean hasNextPage,
        List<MarketDataIssue> issues
) {
    public MarketSearchPage {
        tickers = List.copyOf(tickers);
        issues = List.copyOf(issues);
    }
}
