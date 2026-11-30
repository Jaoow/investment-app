package dev.jaoow.investmentapp.application.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;
import java.util.List;

public record MarketAssetSettingsRequest(@NotNull List<@NotNull @Valid Asset> assets) {
    public record Asset(
            @NotBlank String symbol,
            @NotNull @DecimalMin("0") @DecimalMax("100") @Digits(integer = 3, fraction = 2) BigDecimal targetPercentage,
            @Positive @Digits(integer = 15, fraction = 4) BigDecimal priceCeiling,
            @NotNull Boolean contributionEnabled) {
    }
}
