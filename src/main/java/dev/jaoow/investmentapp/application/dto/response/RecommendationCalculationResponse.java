package dev.jaoow.investmentapp.application.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record RecommendationCalculationResponse(
        BigDecimal investmentAmount,
        BigDecimal allocatedAmount,
        BigDecimal remainingAmount,
        String remainingReasonCode,
        String remainingReason,
        List<Recommendation> recommendations,
        List<ExcludedSuggestionResponse> excludedAssets,
        boolean configurationRequired,
        String configurationMessage,
        String disclaimer
) {
    /**
     * {@code score} and {@code recommendationLevel} are deprecated and always {@code null}: ranking is given by the
     * list order and {@code projectedGapPercentage}. The keys are kept so existing clients do not break.
     */
    public record Recommendation(
            String ticker,
            String assetName,
            @Deprecated @JsonInclude(JsonInclude.Include.ALWAYS) BigDecimal score,
            @Deprecated @JsonInclude(JsonInclude.Include.ALWAYS) String recommendationLevel,
            BigDecimal suggestedAmount,
            BigDecimal rebalancingAmount,
            BigDecimal redistributedAmount,
            BigDecimal suggestedQuantity,
            BigDecimal currentAllocation,
            BigDecimal targetAllocation,
            BigDecimal projectedGapPercentage,
            BigDecimal currentPrice,
            BigDecimal ceilingPrice,
            BigDecimal dailyVariation,
            List<String> explanation,
            String quoteProvider,
            Instant quoteObservedAt
    ) {
    }
}