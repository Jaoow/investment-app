package dev.jaoow.investmentapp.application.service.recommendation;

import dev.jaoow.investmentapp.domain.model.AssetCategory;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Splits a contribution among purchasable candidates without ever exceeding a candidate's projected gap, its class
 * remaining limit or the contribution itself. Cash that cannot be used under those limits stays as residual.
 */
@Component
public class RecommendationAllocator {

    public AllocationResult allocate(BigDecimal amount, List<PurchaseCandidate> candidates,
                                     Map<AssetCategory, BigDecimal> categoryHeadroom) {
        return allocate(amount, candidates, categoryHeadroom, RecommendationOrder.exact());
    }

    public AllocationResult allocate(BigDecimal amount, List<PurchaseCandidate> candidates,
                                     Map<AssetCategory, BigDecimal> categoryHeadroom,
                                     Comparator<PurchaseCandidate> order) {
        List<MutableAllocation> ranked = candidates.stream().sorted(order).map(MutableAllocation::new).toList();
        Map<AssetCategory, BigDecimal> categoryRemaining = new HashMap<>();
        ranked.forEach(entry -> categoryRemaining.putIfAbsent(entry.category(),
                categoryHeadroom.getOrDefault(entry.category(), BigDecimal.ZERO).max(BigDecimal.ZERO)));

        List<MutableAllocation> active = ranked.stream()
                .filter(entry -> fitsOneUnit(entry, categoryRemaining))
                .toList();
        Map<AssetCategory, MutableGroup> groups = new LinkedHashMap<>();
        for (MutableAllocation entry : active) {
            groups.computeIfAbsent(entry.category(), category ->
                    new MutableGroup(categoryRemaining.get(category))).add(entry);
        }
        distributeGroupBudgets(amount, new ArrayList<>(groups.values()));

        BigDecimal remaining = amount;
        for (MutableGroup group : groups.values()) {
            for (MutableAllocation entry : group.entries) {
                BigDecimal share = group.budget.multiply(entry.candidate.targetGapAmount())
                        .divide(group.totalGap, 12, RoundingMode.DOWN);
                BigDecimal spendLimit = share.min(entry.remainingCapacity).min(remaining)
                        .min(categoryRemaining.get(entry.category()));
                BigDecimal spent = entry.addRebalancing(integerUnits(spendLimit, entry.candidate.price()));
                remaining = remaining.subtract(spent);
                categoryRemaining.merge(entry.category(), spent, BigDecimal::subtract);
            }
        }

        // Step 5: one unit at a time to the candidate with the largest remaining gap that still fits, so a larger
        // gap never ends with less money than a smaller one at the same price. Exact ties follow the ranking.
        while (true) {
            MutableAllocation best = null;
            for (MutableAllocation entry : active) {
                if (entry.candidate.price().compareTo(remaining) > 0 || !fitsOneUnit(entry, categoryRemaining)) continue;
                if (best == null || entry.remainingCapacity.compareTo(best.remainingCapacity) > 0) best = entry;
            }
            if (best == null) break;
            BigDecimal spent = best.addRedistributed(BigDecimal.ONE);
            remaining = remaining.subtract(spent);
            categoryRemaining.merge(best.category(), spent, BigDecimal::subtract);
        }

        Map<String, BigDecimal> capacity = new LinkedHashMap<>();
        ranked.forEach(entry -> capacity.put(entry.candidate.tickerSymbol(), capacityLeft(entry, categoryRemaining)));
        return new AllocationResult(
                ranked.stream()
                        .filter(entry -> entry.quantity.signum() > 0)
                        .map(MutableAllocation::toAllocation)
                        .toList(),
                remaining,
                residualReason(remaining, ranked, categoryRemaining),
                capacity);
    }

    /**
     * Cash is the binding constraint when an asset's own gap still fits a unit and its class limit is not tighter than
     * the cash left; otherwise the gaps or class limits are exhausted.
     */
    private ResidualReason residualReason(BigDecimal remaining, List<MutableAllocation> ranked,
                                          Map<AssetCategory, BigDecimal> categoryRemaining) {
        if (remaining.signum() <= 0) return null;
        if (ranked.isEmpty()) return ResidualReason.NO_ELIGIBLE_ASSETS;
        boolean cashBlocked = ranked.stream().anyMatch(entry -> {
            BigDecimal price = entry.candidate.price();
            BigDecimal classLeft = categoryRemaining.get(entry.category());
            return entry.remainingCapacity.compareTo(price) >= 0
                    && (classLeft.compareTo(price) >= 0 || classLeft.compareTo(remaining) >= 0);
        });
        return cashBlocked ? ResidualReason.INSUFFICIENT_FOR_UNIT : ResidualReason.NO_GAP_AVAILABLE;
    }

    private boolean fitsOneUnit(MutableAllocation entry, Map<AssetCategory, BigDecimal> categoryRemaining) {
        return capacityLeft(entry, categoryRemaining).compareTo(entry.candidate.price()) >= 0;
    }

    private BigDecimal capacityLeft(MutableAllocation entry, Map<AssetCategory, BigDecimal> categoryRemaining) {
        return entry.remainingCapacity.min(categoryRemaining.get(entry.category())).max(BigDecimal.ZERO);
    }

    private void distributeGroupBudgets(BigDecimal amount, List<MutableGroup> active) {
        BigDecimal remaining = amount;
        while (!active.isEmpty() && remaining.signum() > 0) {
            BigDecimal budget = remaining;
            BigDecimal totalGap = active.stream().map(group -> group.totalGap).reduce(BigDecimal.ZERO, BigDecimal::add);
            List<MutableGroup> capped = active.stream().filter(group ->
                    proportionalShare(budget, group.totalGap, totalGap).compareTo(group.capacity()) >= 0).toList();
            if (capped.isEmpty()) {
                active.forEach(group -> group.budget = proportionalShare(budget, group.totalGap, totalGap));
                break;
            }
            for (MutableGroup group : capped) {
                group.budget = group.capacity();
                remaining = remaining.subtract(group.budget);
                active.remove(group);
            }
        }
    }

    private BigDecimal proportionalShare(BigDecimal budget, BigDecimal gap, BigDecimal totalGap) {
        return budget.multiply(gap).divide(totalGap, 12, RoundingMode.DOWN);
    }

    private BigDecimal integerUnits(BigDecimal amount, BigDecimal unitPrice) {
        return amount.divideToIntegralValue(unitPrice).setScale(0, RoundingMode.DOWN);
    }

    private static final class MutableGroup {
        private final BigDecimal categoryCapacity;
        private final List<MutableAllocation> entries = new ArrayList<>();
        private BigDecimal totalGap = BigDecimal.ZERO;
        private BigDecimal budget = BigDecimal.ZERO;

        private MutableGroup(BigDecimal categoryCapacity) {
            this.categoryCapacity = categoryCapacity;
        }

        private void add(MutableAllocation entry) {
            entries.add(entry);
            totalGap = totalGap.add(entry.candidate.targetGapAmount());
        }

        private BigDecimal capacity() {
            return totalGap.min(categoryCapacity);
        }
    }

    private static final class MutableAllocation {
        private final PurchaseCandidate candidate;
        private BigDecimal remainingCapacity;
        private BigDecimal quantity = BigDecimal.ZERO;
        private BigDecimal rebalancingValue = BigDecimal.ZERO;
        private BigDecimal redistributedValue = BigDecimal.ZERO;

        private MutableAllocation(PurchaseCandidate candidate) {
            this.candidate = candidate;
            this.remainingCapacity = candidate.targetGapAmount().max(BigDecimal.ZERO);
        }

        private AssetCategory category() {
            return candidate.category();
        }

        private BigDecimal addRebalancing(BigDecimal units) {
            BigDecimal value = add(units);
            rebalancingValue = rebalancingValue.add(value);
            return value;
        }

        private BigDecimal addRedistributed(BigDecimal units) {
            BigDecimal value = add(units);
            redistributedValue = redistributedValue.add(value);
            return value;
        }

        private BigDecimal add(BigDecimal units) {
            if (units.signum() <= 0) return BigDecimal.ZERO;
            BigDecimal value = units.multiply(candidate.price());
            quantity = quantity.add(units);
            remainingCapacity = remainingCapacity.subtract(value);
            return value;
        }

        private RecommendationAllocation toAllocation() {
            return new RecommendationAllocation(candidate, quantity, rebalancingValue.add(redistributedValue),
                    rebalancingValue, redistributedValue);
        }
    }
}
