package dev.jaoow.investmentapp.application.service.recommendation;

import dev.jaoow.investmentapp.domain.model.AssetCategory;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
public class RecommendationAllocator {

    public List<RecommendationAllocation> allocate(BigDecimal amount, List<PurchaseCandidate> candidates,
                                                   Map<AssetCategory, BigDecimal> categoryHeadroom) {
        List<MutableAllocation> allocations = candidates.stream()
                .filter(candidate -> candidate.targetGapAmount().compareTo(candidate.price()) >= 0)
                .filter(candidate -> categoryHeadroom.getOrDefault(candidate.category(), BigDecimal.ZERO)
                        .compareTo(candidate.price()) >= 0)
                .sorted(Comparator.comparing(PurchaseCandidate::targetGapAmount).reversed()
                        .thenComparing((left, right) -> left.price().multiply(right.ceiling())
                                .compareTo(right.price().multiply(left.ceiling())))
                        .thenComparing(PurchaseCandidate::tickerSymbol))
                .map(MutableAllocation::new)
                .collect(ArrayList::new, ArrayList::add, ArrayList::addAll);

        Map<AssetCategory, MutableGroup> groups = new LinkedHashMap<>();
        for (MutableAllocation entry : allocations) {
            groups.computeIfAbsent(entry.candidate.category(), category ->
                    new MutableGroup(categoryHeadroom.get(category))).add(entry);
        }
        distributeGroupBudgets(amount, new ArrayList<>(groups.values()));
        BigDecimal remaining = amount;
        Map<AssetCategory, BigDecimal> categoryRemaining = new LinkedHashMap<>(categoryHeadroom);
        for (MutableGroup group : groups.values()) {
            for (MutableAllocation entry : group.entries) {
                BigDecimal share = group.budget.multiply(entry.candidate.targetGapAmount())
                        .divide(group.totalGap, 12, RoundingMode.DOWN);
                BigDecimal spendLimit = share.min(entry.remainingCapacity).min(remaining)
                        .min(categoryRemaining.get(entry.candidate.category()));
                BigDecimal quantity = integerUnits(spendLimit, entry.candidate.price());
                entry.add(quantity);
                BigDecimal spent = quantity.multiply(entry.candidate.price());
                remaining = remaining.subtract(spent);
                categoryRemaining.compute(entry.candidate.category(), (category, value) -> value.subtract(spent));
            }
        }
        allocateResidualByPriority(allocations, remaining, categoryRemaining);

        return allocations.stream()
                .filter(entry -> entry.quantity.compareTo(BigDecimal.ZERO) > 0)
                .map(entry -> new RecommendationAllocation(entry.candidate, entry.quantity, entry.allocatedValue))
                .toList();
    }

    public List<RecommendationAllocation> allocateResidual(BigDecimal amount, List<PurchaseCandidate> candidates,
                                                            List<RecommendationAllocation> rebalanced) {
        Map<String, MutableAllocation> allocations = new LinkedHashMap<>();
        for (PurchaseCandidate candidate : candidates) {
            allocations.put(candidate.tickerSymbol(), new MutableAllocation(candidate));
        }
        BigDecimal remaining = amount;
        for (RecommendationAllocation allocation : rebalanced) {
            allocations.get(allocation.candidate().tickerSymbol()).add(allocation.quantity());
            remaining = remaining.subtract(allocation.estimatedValue());
        }
        BigDecimal budget = remaining;
        BigDecimal targets = candidates.stream().map(PurchaseCandidate::targetPercentage)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (targets.signum() > 0) {
            for (MutableAllocation entry : allocations.values()) {
                BigDecimal share = budget.multiply(entry.candidate.targetPercentage())
                        .divide(targets, 12, RoundingMode.DOWN).min(remaining);
                BigDecimal quantity = integerUnits(share, entry.candidate.price());
                entry.add(quantity);
                remaining = remaining.subtract(quantity.multiply(entry.candidate.price()));
            }
        }
        for (MutableAllocation entry : allocations.values()) {
            BigDecimal quantity = integerUnits(remaining, entry.candidate.price());
            entry.add(quantity);
            remaining = remaining.subtract(quantity.multiply(entry.candidate.price()));
        }
        return allocations.values().stream()
                .filter(entry -> entry.quantity.signum() > 0)
                .map(entry -> new RecommendationAllocation(entry.candidate, entry.quantity, entry.allocatedValue))
                .toList();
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

    private void allocateResidualByPriority(List<MutableAllocation> active, BigDecimal remaining,
                                            Map<AssetCategory, BigDecimal> categoryRemaining) {
        BigDecimal residual = remaining;
        for (MutableAllocation entry : active) {
            BigDecimal spendLimit = residual.min(entry.remainingCapacity)
                    .min(categoryRemaining.get(entry.candidate.category()));
            BigDecimal quantity = integerUnits(spendLimit, entry.candidate.price());
            entry.add(quantity);
            BigDecimal spent = quantity.multiply(entry.candidate.price());
            residual = residual.subtract(spent);
            categoryRemaining.compute(entry.candidate.category(), (category, value) -> value.subtract(spent));
        }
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

    private BigDecimal integerUnits(BigDecimal amount, BigDecimal unitPrice) {
        return amount.divideToIntegralValue(unitPrice).setScale(0, RoundingMode.DOWN);
    }

    private static final class MutableAllocation {
        private final PurchaseCandidate candidate;
        private BigDecimal remainingCapacity;
        private BigDecimal quantity = BigDecimal.ZERO;
        private BigDecimal allocatedValue = BigDecimal.ZERO;

        private MutableAllocation(PurchaseCandidate candidate) {
            this.candidate = candidate;
            this.remainingCapacity = candidate.targetGapAmount();
        }

        private void add(BigDecimal additionalQuantity) {
            if (additionalQuantity.compareTo(BigDecimal.ZERO) <= 0) {
                return;
            }
            BigDecimal addedValue = additionalQuantity.multiply(candidate.price());
            quantity = quantity.add(additionalQuantity);
            allocatedValue = allocatedValue.add(addedValue);
            remainingCapacity = remainingCapacity.subtract(addedValue);
        }
    }
}
