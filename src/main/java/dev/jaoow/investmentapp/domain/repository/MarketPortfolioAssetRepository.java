package dev.jaoow.investmentapp.domain.repository;

import dev.jaoow.investmentapp.domain.entity.MarketPortfolioAsset;
import dev.jaoow.investmentapp.domain.entity.MarketPortfolioAssetId;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MarketPortfolioAssetRepository extends JpaRepository<MarketPortfolioAsset, MarketPortfolioAssetId> {
    List<MarketPortfolioAsset> findAllByIdPortfolioId(Long portfolioId);
}
