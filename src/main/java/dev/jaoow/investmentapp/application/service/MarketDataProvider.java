package dev.jaoow.investmentapp.application.service;

import dev.jaoow.investmentapp.application.model.MarketQuote;
import dev.jaoow.investmentapp.application.model.MarketSearchPage;

import java.util.List;
import java.util.Map;

public interface MarketDataProvider {
    String marketCode();

    String normalizeSymbol(String symbol);

    Map<String, MarketQuote> getQuotes(List<String> symbols);

    MarketSearchPage search(String query, int page, int pageSize);
}
