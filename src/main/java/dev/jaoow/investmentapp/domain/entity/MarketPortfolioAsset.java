package dev.jaoow.investmentapp.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Entity
@Getter
@Setter
public class MarketPortfolioAsset {
    @EmbeddedId
    private MarketPortfolioAssetId id;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false, precision = 5, scale = 2)
    private BigDecimal targetPercentage = BigDecimal.ZERO;

    @Column(precision = 19, scale = 4)
    private BigDecimal priceCeiling;

    @Column(nullable = false)
    private boolean contributionEnabled = true;
}
