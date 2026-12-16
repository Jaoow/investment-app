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
    void reportsInsufficientCashWhenTheLeftoverIsSmallerThanAUnitInASingleClass() {
        // Single class: its limit equals the cash left (10), but ABC's own gap still fits a unit of 30.
        AllocationResult result = allocator.allocate(new BigDecimal("100"), List.of(
                        candidate("ABC", AssetCategory.EQUITIES, "30", "500", "20")),
                Map.of(AssetCategory.EQUITIES, new BigDecimal("100")));

        assertEquals(new BigDecimal("3"), quantityFor(result, "ABC"));
        assertEquals(0, BigDecimal.TEN.compareTo(result.remainingAmount()));
        assertEquals(ResidualReason.INSUFFICIENT_FOR_UNIT, result.residualReason());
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

    @Test
    void breaksGapsWithinTheToleranceBandByDiscountButDistributesByExactGap() {
        // P = 10000 -> 1 p.p. = 100. Gaps 1.05 and 1.00 p.p. share band floor(gap / 0.10) = 10.
        AllocationResult result = allocator.allocate(new BigDecimal("205"), List.of(
                        candidate("AAA", "5", "105", "10"),
                        candidate("BBB", "5", "100", "40")),
                Map.of(AssetCategory.EQUITIES, new BigDecimal("100000")),
                RecommendationOrder.withTolerance(new BigDecimal("0.10"), new BigDecimal("10000")));

        assertEquals(List.of("BBB", "AAA"), tickers(result));
        assertEquals(new BigDecimal("21"), quantityFor(result, "AAA"));
        assertEquals(new BigDecimal("20"), quantityFor(result, "BBB"));
    }

    @Test
    void ranksByGapWhenCloseGapsFallInDifferentBands() {
        // 1.10 p.p. is band 11 and 1.09 p.p. is band 10: the band edge wins over a larger discount.
        AllocationResult result = allocator.allocate(new BigDecimal("1000"), List.of(
                        candidate("AAA", "1", "110", "1"),
                        candidate("BBB", "1", "109", "90")),
                Map.of(AssetCategory.EQUITIES, new BigDecimal("100000")),
                RecommendationOrder.withTolerance(new BigDecimal("0.10"), new BigDecimal("10000")));

        assertEquals(List.of("AAA", "BBB"), tickers(result));
    }

    @Test
    void zeroToleranceFallsBackToExactGapOrder() {
        AllocationResult result = allocator.allocate(new BigDecimal("205"), List.of(
                        candidate("AAA", "5", "105", "10"),
                        candidate("BBB", "5", "100", "40")),
                Map.of(AssetCategory.EQUITIES, new BigDecimal("100000")),
                RecommendationOrder.withTolerance(BigDecimal.ZERO, new BigDecimal("10000")));

        assertEquals(List.of("AAA", "BBB"), tickers(result));
    }

    private List<String> tickers(AllocationResult result) {
        return result.allocations().stream().map(a -> a.candidate().tickerSymbol()).toList();
    }

    static java.util.stream.IntStream seeds() {
        return java.util.stream.IntStream.rangeClosed(1, 60);
    }

    @org.junit.jupiter.params.ParameterizedTest(name = "seed {0}")
    @org.junit.jupiter.params.provider.MethodSource("seeds")
    void respectsCashUnitsCeilingGapAndClassLimits(int seed) {
        Scenario scenario = Scenario.random(seed, false);
        AllocationResult result = allocator.allocate(scenario.amount, scenario.candidates, scenario.headroom,
                RecommendationOrder.withTolerance(new BigDecimal("0.10"), scenario.projectedTotal));

        BigDecimal total = totalValue(result);
        org.junit.jupiter.api.Assertions.assertTrue(total.compareTo(scenario.amount) <= 0, "total <= amount");
        org.junit.jupiter.api.Assertions.assertEquals(0, result.remainingAmount().compareTo(scenario.amount.subtract(total)));
        org.junit.jupiter.api.Assertions.assertTrue(result.remainingAmount().signum() >= 0, "residual >= 0");
        Map<AssetCategory, BigDecimal> perClass = new java.util.EnumMap<>(AssetCategory.class);
        for (RecommendationAllocation allocation : result.allocations()) {
            PurchaseCandidate candidate = allocation.candidate();
            BigDecimal quantity = allocation.quantity();
            org.junit.jupiter.api.Assertions.assertTrue(quantity.signum() > 0 && quantity.stripTrailingZeros().scale() <= 0,
                    "positive whole units for " + candidate.tickerSymbol());
            org.junit.jupiter.api.Assertions.assertTrue(candidate.price().compareTo(candidate.ceiling()) <= 0, "price <= ceiling");
            org.junit.jupiter.api.Assertions.assertEquals(0,
                    allocation.estimatedValue().compareTo(quantity.multiply(candidate.price())));
            org.junit.jupiter.api.Assertions.assertEquals(0, allocation.estimatedValue()
                    .compareTo(allocation.rebalancingValue().add(allocation.redistributedValue())));
            org.junit.jupiter.api.Assertions.assertTrue(allocation.estimatedValue().compareTo(candidate.targetGapAmount()) <= 0,
                    "value <= gap for " + candidate.tickerSymbol());
            perClass.merge(candidate.category(), allocation.estimatedValue(), BigDecimal::add);
        }
        perClass.forEach((category, value) -> org.junit.jupiter.api.Assertions.assertTrue(
                value.compareTo(scenario.headroom.get(category)) <= 0, "class limit " + category));
    }

    @org.junit.jupiter.params.ParameterizedTest(name = "seed {0}")
    @org.junit.jupiter.params.provider.MethodSource("seeds")
    void ignoresDailyChangeAndDiscountOutsideBandTiesAndIsDeterministic(int seed) {
        Scenario scenario = Scenario.random(seed, false);
        // Tolerance 0: exact gaps are distinct, so the discount never decides the order.
        java.util.Comparator<PurchaseCandidate> order = RecommendationOrder.withTolerance(BigDecimal.ZERO, scenario.projectedTotal);
        AllocationResult baseline = allocator.allocate(scenario.amount, scenario.candidates, scenario.headroom, order);
        AllocationResult again = allocator.allocate(scenario.amount, new java.util.ArrayList<>(scenario.candidates),
                scenario.headroom, order);
        org.junit.jupiter.api.Assertions.assertEquals(summary(baseline), summary(again));

        List<PurchaseCandidate> changed = new java.util.ArrayList<>();
        for (int index = 0; index < scenario.candidates.size(); index++) {
            PurchaseCandidate c = scenario.candidates.get(index);
            BigDecimal ceiling = c.ceiling().multiply(BigDecimal.ONE.add(BigDecimal.valueOf(index, 1)));
            BigDecimal discount = ceiling.subtract(c.price()).multiply(BigDecimal.valueOf(100))
                    .divide(ceiling, 16, java.math.RoundingMode.HALF_UP);
            changed.add(new PurchaseCandidate(c.tickerSymbol(), c.category(), c.price(), ceiling,
                    c.currentPercentage(), c.targetPercentage(), discount,
                    BigDecimal.valueOf(-7L * (index + 1)), c.targetGapAmount(), c.projectedGapPercentage(), c.reasons()));
        }
        java.util.Collections.reverse(changed);
        org.junit.jupiter.api.Assertions.assertEquals(summary(baseline),
                summary(allocator.allocate(scenario.amount, changed, scenario.headroom, order)));
    }

    @org.junit.jupiter.params.ParameterizedTest(name = "seed {0}")
    @org.junit.jupiter.params.provider.MethodSource("seeds")
    void neverGivesALargerGapLessMoneyThanASmallerGapAtTheSamePriceAndClass(int seed) {
        Scenario scenario = Scenario.random(seed, true);
        AllocationResult result = allocator.allocate(scenario.amount, scenario.candidates, scenario.headroom,
                RecommendationOrder.withTolerance(new BigDecimal("0.10"), scenario.projectedTotal));
        for (PurchaseCandidate left : scenario.candidates) {
            for (PurchaseCandidate right : scenario.candidates) {
                if (left.category() != right.category() || left.price().compareTo(right.price()) != 0) continue;
                if (left.targetGapAmount().compareTo(right.targetGapAmount()) > 0) {
                    org.junit.jupiter.api.Assertions.assertTrue(
                            valueFor(result, left.tickerSymbol()).compareTo(valueFor(result, right.tickerSymbol())) >= 0,
                            left.tickerSymbol() + " (larger gap) received less than " + right.tickerSymbol());
                }
            }
        }
    }

    private BigDecimal valueFor(AllocationResult result, String ticker) {
        return result.allocations().stream()
                .filter(allocation -> allocation.candidate().tickerSymbol().equals(ticker))
                .map(RecommendationAllocation::estimatedValue)
                .findFirst()
                .orElse(BigDecimal.ZERO);
    }

    private List<String> summary(AllocationResult result) {
        List<String> lines = new java.util.ArrayList<>(result.allocations().stream()
                .map(a -> a.candidate().tickerSymbol() + ":" + a.quantity().stripTrailingZeros().toPlainString()
                        + ":" + a.estimatedValue().stripTrailingZeros().toPlainString())
                .toList());
        lines.add("residual:" + result.remainingAmount().stripTrailingZeros().toPlainString() + ":" + result.residualReason());
        return lines;
    }

    private record Scenario(BigDecimal amount, List<PurchaseCandidate> candidates,
                            Map<AssetCategory, BigDecimal> headroom, BigDecimal projectedTotal) {

        static Scenario random(int seed, boolean samePrice) {
            java.util.Random random = new java.util.Random(seed);
            AssetCategory[] categories = {AssetCategory.EQUITIES, AssetCategory.REAL_ESTATE_FUNDS, AssetCategory.FIXED_INCOME};
            BigDecimal amount = BigDecimal.valueOf(100 + random.nextInt(5000));
            BigDecimal projectedTotal = amount.add(BigDecimal.valueOf(random.nextInt(20000)));
            Map<AssetCategory, BigDecimal> headroom = new java.util.EnumMap<>(AssetCategory.class);
            for (AssetCategory category : categories) {
                headroom.put(category, BigDecimal.valueOf(random.nextInt(4000), 2).multiply(BigDecimal.TEN));
            }
            List<PurchaseCandidate> candidates = new java.util.ArrayList<>();
            int count = 3 + random.nextInt(8);
            for (int index = 0; index < count; index++) {
                BigDecimal price = samePrice ? BigDecimal.TEN : BigDecimal.valueOf(100 + random.nextInt(8000), 2);
                BigDecimal ceiling = price.multiply(BigDecimal.valueOf(105 + random.nextInt(100), 2));
                // Distinct exact gaps (the index is added in cents) so tolerance 0 never needs the discount.
                BigDecimal gap = BigDecimal.valueOf(random.nextInt(300000) * 100L + index, 4);
                BigDecimal discount = ceiling.subtract(price).multiply(BigDecimal.valueOf(100))
                        .divide(ceiling, 16, java.math.RoundingMode.HALF_UP);
                candidates.add(new PurchaseCandidate("T" + index, categories[random.nextInt(categories.length)], price,
                        ceiling, BigDecimal.ZERO, BigDecimal.TEN, discount,
                        BigDecimal.valueOf(random.nextInt(2000) - 1000, 2), gap,
                        gap.multiply(BigDecimal.valueOf(100)).divide(projectedTotal, 8, java.math.RoundingMode.HALF_UP),
                        List.of()));
            }
            return new Scenario(amount, candidates, headroom, projectedTotal);
        }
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
