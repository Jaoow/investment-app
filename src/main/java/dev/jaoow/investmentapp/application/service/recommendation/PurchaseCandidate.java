package dev.jaoow.investmentapp.application.service.recommendation;

import dev.jaoow.investmentapp.domain.model.AssetCategory;
import java.math.BigDecimal;
import java.util.List;

public record PurchaseCandidate(
        String tickerSymbol,
        AssetCategory category,
        BigDecimal price,
        BigDecimal ceiling,
        BigDecimal currentPercentage,
        BigDecimal targetPercentage,
        BigDecimal ceilingDistancePercentage,
        BigDecimal dailyChangePercent,
        BigDecimal targetGapAmount,
        BigDecimal projectedGapPercentage,
        List<String> reasons
) {
}
