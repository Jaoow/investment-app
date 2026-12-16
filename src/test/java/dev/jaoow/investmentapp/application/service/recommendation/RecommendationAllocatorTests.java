package dev.jaoow.investmentapp.application.service.recommendation;

import org.junit.jupiter.api.Test;
import dev.jaoow.investmentapp.domain.model.AssetCategory;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RecommendationAllocatorTests {

    private final RecommendationAllocator allocator = new RecommendationAllocator();

    @Test
    void ranksAndDistributesByProjectedGapRatherThanCeilingDiscount() {
        PurchaseCandidate abc = candidate("ABC", "10", "60", "0");
        PurchaseCandidate xyz = candidate("XYZ", "10", "40", "90");

        AllocationResult result = allocate(new BigDecimal("100"), List.of(xyz, abc));

        assertEquals(List.of("ABC", "XYZ"), result.allocations().stream().map(a -> a.candidate().tickerSymbol()).toList());
        assertEquals(new BigDecimal("6"), quantityFor(result, "ABC"));
        assertEquals(new BigDecimal("4"), quantityFor(result, "XYZ"));
    }

    @Test
    void breaksEqualGapTiesUsingUnsaturatedDiscountThenTicker() {
        AllocationResult result = allocate(new BigDecimal("90"), List.of(
                candidate("ABC", "10", "30", "40"),
                candidate("XYZ", "10", "30", "80"),
                candidate("DEF", "10", "30", "80")));

        assertEquals(List.of("DEF", "XYZ", "ABC"),
                result.allocations().stream().map(a -> a.candidate().tickerSymbol()).toList());
    }

    @Test
    void allocatesEachCappedGapBeforeLeavingResidual() {
        AllocationResult result = allocate(new BigDecimal("200"), List.of(
                candidate("ABC", "50", "60", "20"),
                candidate("XYZ", "50", "60", "10")));

        assertEquals(new BigDecimal("1"), quantityFor(result, "ABC"));
        assertEquals(new BigDecimal("1"), quantityFor(result, "XYZ"));
        assertEquals(new BigDecimal("100"), totalValue(result));
    }

    @Test
    void usesResidualForTheHighestPriorityThatCanAffordAUnit() {
        AllocationResult result = allocate(new BigDecimal("150"), List.of(
                candidate("ABC", "100", "500", "20"),
                candidate("XYZ", "50", "400", "80")));

        assertEquals(new BigDecimal("1"), quantityFor(result, "ABC"));
        assertEquals(new BigDecimal("1"), quantityFor(result, "XYZ"));
        assertEquals(new BigDecimal("150"), totalValue(result));
    }

    @Test
    void leavesBudgetAsResidualWhenNoWholeUnitFits() {
        AllocationResult result = allocate(
                new BigDecimal("90"),
                List.of(candidate("ABC", "100", "500", "1.0")));

        assertEquals(0, result.allocations().size());
        assertEquals(new BigDecimal("90"), result.remainingAmount());
        assertEquals(ResidualReason.INSUFFICIENT_FOR_UNIT, result.residualReason());
    }

    @Test
    void neverAllocatesBeyondTargetHeadroomOrBudget() {
        // "Sem ultrapassar alvo": gap 60, price 50 -> at most one unit, 150 stays as residual.
        AllocationResult result = allocate(
                new BigDecimal("200"),
                List.of(candidate("ABC", "50", "60", "1.0")));

        assertEquals(new BigDecimal("1"), quantityFor(result, "ABC"));
        assertEquals(new BigDecimal("50"), totalValue(result));
        assertEquals(new BigDecimal("150"), result.remainingAmount());
        assertEquals(ResidualReason.NO_GAP_AVAILABLE, result.residualReason());
    }

    @Test
    void reportsRebalancingAndRedistributedValuesSeparately() {
        AllocationResult result = allocate(new BigDecimal("150"), List.of(
                candidate("ABC", "100", "500", "20"),
                candidate("XYZ", "50", "400", "80")));

        RecommendationAllocation abc = allocationFor(result, "ABC");
        RecommendationAllocation xyz = allocationFor(result, "XYZ");
        assertEquals(0, abc.rebalancingValue().signum());
        assertEquals(0, new BigDecimal("100").compareTo(abc.redistributedValue()));
        assertEquals(0, new BigDecimal("50").compareTo(xyz.rebalancingValue()));
        assertEquals(0, xyz.redistributedValue().signum());
    }

    @Test
    void leavesResidualWhenClassLimitIsReachedInsteadOfExceedingIt() {
        AllocationResult result = allocator.allocate(new BigDecimal("100"), List.of(
                        candidate("ABC", AssetCategory.EQUITIES, "10", "100", "20")),
                Map.of(AssetCategory.EQUITIES, new BigDecimal("30")));

        assertEquals(new BigDecimal("3"), quantityFor(result, "ABC"));
        assertEquals(0, new BigDecimal("70").compareTo(result.remainingAmount()));
        assertEquals(ResidualReason.NO_GAP_AVAILABLE, result.residualReason());
    }

    @Test
    void reportsNoEligibleAssetsWhenThereAreNoCandidates() {
        AllocationResult result = allocate(new BigDecimal("100"), List.of());

        assertEquals(ResidualReason.NO_ELIGIBLE_ASSETS, result.residualReason());
        assertEquals(new BigDecimal("100"), result.remainingAmount());
    }

    @Test
    void sharesClassHeadroomAndRedistributesToOtherClasses() {
        AllocationResult result = allocator.allocate(new BigDecimal("100"), List.of(
                        candidate("ABC", AssetCategory.EQUITIES, "10", "100", "20"),
                        candidate("DEF", AssetCategory.EQUITIES, "10", "100", "10"),
                        candidate("XYZ", AssetCategory.REAL_ESTATE_FUNDS, "10", "100", "10")),
                Map.of(AssetCategory.EQUITIES, new BigDecimal("40"),
                        AssetCategory.REAL_ESTATE_FUNDS, new BigDecimal("100")));

        assertEquals(new BigDecimal("2"), quantityFor(result, "ABC"));
        assertEquals(new BigDecimal("2"), quantityFor(result, "DEF"));
        assertEquals(new BigDecimal("6"), quantityFor(result, "XYZ"));
    }

    private AllocationResult allocate(BigDecimal amount, List<PurchaseCandidate> candidates) {
        return allocator.allocate(amount, candidates, Map.of(AssetCategory.EQUITIES, new BigDecimal("100000")));
    }

    private PurchaseCandidate candidate(String ticker, String price, String gap, String discount) {
        return candidate(ticker, AssetCategory.EQUITIES, price, gap, discount);
    }

    private PurchaseCandidate candidate(String ticker, AssetCategory category, String price, String gap, String discount) {
        return new PurchaseCandidate(
                ticker,
                category,
                new BigDecimal(price),
                new BigDecimal(price).multiply(BigDecimal.valueOf(100))
                        .divide(BigDecimal.valueOf(100).subtract(new BigDecimal(discount)), 12, java.math.RoundingMode.HALF_UP),
                BigDecimal.ZERO,
                BigDecimal.valueOf(100),
                new BigDecimal(discount),
                null,
                new BigDecimal(gap),
                BigDecimal.TEN,
                List.of()
        );
    }

    private RecommendationAllocation allocationFor(AllocationResult result, String ticker) {
        return result.allocations().stream()
                .filter(allocation -> allocation.candidate().tickerSymbol().equals(ticker))
                .findFirst()
                .orElseThrow();
    }

    private BigDecimal quantityFor(AllocationResult result, String ticker) {
        return result.allocations().stream()
                .filter(allocation -> allocation.candidate().tickerSymbol().equals(ticker))
                .map(RecommendationAllocation::quantity)
                .findFirst()
                .orElse(BigDecimal.ZERO);
    }

    private BigDecimal totalValue(AllocationResult result) {
        return result.allocations().stream()
                .map(RecommendationAllocation::estimatedValue)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
