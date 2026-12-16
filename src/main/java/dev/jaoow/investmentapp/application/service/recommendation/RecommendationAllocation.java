package dev.jaoow.investmentapp.application.service.recommendation;

import java.math.BigDecimal;

/**
 * @param rebalancingValue  value bought by the proportional split of the contribution (steps 3 and 4)
 * @param redistributedValue value bought when the leftover cash was redistributed within the same limits (step 5)
 */
public record RecommendationAllocation(
        PurchaseCandidate candidate,
        BigDecimal quantity,
        BigDecimal estimatedValue,
        BigDecimal rebalancingValue,
        BigDecimal redistributedValue
) {
}
