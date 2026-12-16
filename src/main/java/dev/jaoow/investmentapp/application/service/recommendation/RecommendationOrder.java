package dev.jaoow.investmentapp.application.service.recommendation;

import java.util.Comparator;

/** Single source of the candidate ranking used for presentation and for breaking exact redistribution ties. */
public final class RecommendationOrder {

    private RecommendationOrder() {
    }

    /** Largest projected gap first, then largest full ceiling discount, then ticker. */
    public static Comparator<PurchaseCandidate> exact() {
        return Comparator.comparing(PurchaseCandidate::targetGapAmount).reversed()
                .thenComparing(RecommendationOrder::compareDiscount)
                .thenComparing(PurchaseCandidate::tickerSymbol);
    }

    /**
     * Larger discount first. {@code (ceiling - price) / ceiling} is compared through cross-multiplication of
     * {@code price / ceiling}, so no division or rounding is involved.
     */
    static int compareDiscount(PurchaseCandidate left, PurchaseCandidate right) {
        return left.price().multiply(right.ceiling()).compareTo(right.price().multiply(left.ceiling()));
    }
}
