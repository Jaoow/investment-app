package dev.jaoow.investmentapp.application.service.recommendation;

import java.math.BigDecimal;
import java.util.Comparator;

/** Single source of the candidate ranking used for presentation and for breaking exact redistribution ties. */
public final class RecommendationOrder {

    private static final BigDecimal ONE_HUNDRED = BigDecimal.valueOf(100);

    private RecommendationOrder() {
    }

    /** Largest projected gap first, then largest full ceiling discount, then ticker. */
    public static Comparator<PurchaseCandidate> exact() {
        return Comparator.comparing(PurchaseCandidate::targetGapAmount).reversed()
                .thenComparing(RecommendationOrder::compareDiscount)
                .thenComparing(PurchaseCandidate::tickerSymbol);
    }

    /**
     * Groups projected gaps into bands of {@code tolerancePp} percentage points ({@code bucket = floor(gap_pp / tol)})
     * and ranks by band descending, then full ceiling discount, then ticker. Bands keep the comparator transitive;
     * the side effect is that two gaps closer than the tolerance may still fall in different bands (e.g. 0.19 and
     * 0.21 with tolerance 0.10), in which case the larger gap wins regardless of discount. A tolerance of zero or less
     * falls back to {@link #exact()}.
     */
    public static Comparator<PurchaseCandidate> withTolerance(BigDecimal tolerancePp, BigDecimal projectedPortfolioValue) {
        if (tolerancePp == null || tolerancePp.signum() <= 0 || projectedPortfolioValue.signum() <= 0) return exact();
        BigDecimal bandAmount = projectedPortfolioValue.multiply(tolerancePp);
        Comparator<PurchaseCandidate> byBand = Comparator.comparing(
                candidate -> bucket(candidate.targetGapAmount().multiply(ONE_HUNDRED), bandAmount));
        return byBand.reversed()
                .thenComparing(RecommendationOrder::compareDiscount)
                .thenComparing(PurchaseCandidate::tickerSymbol);
    }

    /** Exact floor of {@code numerator / denominator} for a positive denominator, without intermediate rounding. */
    static BigDecimal bucket(BigDecimal numerator, BigDecimal denominator) {
        BigDecimal[] division = numerator.divideAndRemainder(denominator);
        return division[1].signum() < 0 ? division[0].subtract(BigDecimal.ONE) : division[0];
    }

    /**
     * Larger discount first. {@code (ceiling - price) / ceiling} is compared through cross-multiplication of
     * {@code price / ceiling}, so no division or rounding is involved.
     */
    static int compareDiscount(PurchaseCandidate left, PurchaseCandidate right) {
        return left.price().multiply(right.ceiling()).compareTo(right.price().multiply(left.ceiling()));
    }
}
