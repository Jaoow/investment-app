package dev.jaoow.investmentapp.application.model;

public record MarketDataIssue(String symbol, String operation, int status, String message) {
}
