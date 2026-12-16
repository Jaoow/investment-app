package dev.jaoow.investmentapp.application.service.recommendation;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * @param allocations       purchases in ranking order
 * @param remainingAmount   cash that stays in the account
 * @param residualReason    why {@code remainingAmount} could not be used, {@code null} when it is zero
 * @param remainingCapacity per ticker, the smallest of its remaining gap and its class remaining limit
 */
public record AllocationResult(
        List<RecommendationAllocation> allocations,
        BigDecimal remainingAmount,
        ResidualReason residualReason,
        Map<String, BigDecimal> remainingCapacity
) {
}
