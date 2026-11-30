package dev.jaoow.investmentapp.application.service;

import dev.jaoow.investmentapp.domain.entity.AssetAllocation;
import dev.jaoow.investmentapp.domain.entity.CategoryAllocation;
import dev.jaoow.investmentapp.domain.entity.Portfolio;
import dev.jaoow.investmentapp.domain.entity.PortfolioAssetPreference;
import dev.jaoow.investmentapp.domain.model.AssetCategory;
import dev.jaoow.investmentapp.domain.repository.CategoryAllocationRepository;
import dev.jaoow.investmentapp.domain.repository.MarketPortfolioAssetRepository;
import dev.jaoow.investmentapp.domain.repository.PortfolioAssetPreferenceRepository;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;

@Component
public class MarketAllocationSource {
    private final CategoryAllocationRepository allocations;
    private final PortfolioAssetPreferenceRepository preferences;
    private final MarketPortfolioAssetRepository marketAssets;

    public MarketAllocationSource(CategoryAllocationRepository allocations,
                                  PortfolioAssetPreferenceRepository preferences,
                                  MarketPortfolioAssetRepository marketAssets) {
        this.allocations = allocations;
        this.preferences = preferences;
        this.marketAssets = marketAssets;
    }

    public List<CategoryAllocation> allocations(Portfolio portfolio) {
        if (portfolio.getParentPortfolioId() == null) {
            return allocations.findByPortfolioId(portfolio.getId());
        }
        var assets = marketAssets.findAllByIdPortfolioId(portfolio.getId());
        if (assets.isEmpty()) return List.of();
        CategoryAllocation category = new CategoryAllocation();
        category.setCategory(AssetCategory.EQUITIES);
        category.setTargetPercentage(BigDecimal.valueOf(100));
        category.setAssetAllocations(assets.stream().map(asset -> {
            AssetAllocation allocation = new AssetAllocation();
            allocation.setTickerSymbol(asset.getId().getSymbol());
            allocation.setTargetPercentage(asset.getTargetPercentage());
            allocation.setCategoryAllocation(category);
            return allocation;
        }).toList());
        return List.of(category);
    }

    public List<PortfolioAssetPreference> preferences(Portfolio portfolio) {
        if (portfolio.getParentPortfolioId() == null) {
            return preferences.findAllByPortfolioId(portfolio.getId());
        }
        return marketAssets.findAllByIdPortfolioId(portfolio.getId()).stream().map(asset -> {
            PortfolioAssetPreference preference = new PortfolioAssetPreference();
            preference.setTickerSymbol(asset.getId().getSymbol());
            preference.setPriceCeiling(asset.getPriceCeiling());
            preference.setContributionEnabled(asset.isContributionEnabled());
            return preference;
        }).toList();
    }
}
