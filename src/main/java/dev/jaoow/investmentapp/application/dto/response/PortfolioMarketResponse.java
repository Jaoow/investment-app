package dev.jaoow.investmentapp.application.dto.response;

public record PortfolioMarketResponse(
        Long portfolioId,
        Long rootPortfolioId,
        String marketCode,
        String marketName,
        String countryCode,
        String currencyCode
) {
}
