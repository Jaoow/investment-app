package dev.jaoow.investmentapp.domain.repository;

import dev.jaoow.investmentapp.domain.entity.AssetMovement;
import dev.jaoow.investmentapp.domain.entity.Portfolio;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

@Repository
public interface AssetMovementRepository extends JpaRepository<AssetMovement, Long>, JpaSpecificationExecutor<AssetMovement> {

    Page<AssetMovement> findAllByPortfolio(Portfolio portfolio, Pageable pageable);

    void deleteAllByPortfolio(Portfolio portfolio);

    java.util.List<AssetMovement> findAllByPortfolioAndExternalReferenceIn(Portfolio portfolio, java.util.Collection<String> externalReferences);

    java.util.List<AssetMovement> findAllByPortfolioId(Long portfolioId);

    java.util.Optional<AssetMovement> findByPortfolioIdAndAdjustmentRequestId(
            Long portfolioId, java.util.UUID requestId);

}
