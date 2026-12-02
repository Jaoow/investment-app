package dev.jaoow.investmentapp.application.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record MarketPortfolioOverview(
        Long portfolioId, String marketCode, String currency, BigDecimal invested,
        BigDecimal value, BigDecimal profit, List<Position> positions, String quoteError
) {
    public record Position(String symbol, String name, BigDecimal quantity, BigDecimal averagePrice,
                           BigDecimal invested, BigDecimal price, BigDecimal value, BigDecimal profit,
                           Instant quoteObservedAt, String quoteProvider) {
    }
}
