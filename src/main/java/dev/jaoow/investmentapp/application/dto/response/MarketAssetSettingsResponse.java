package dev.jaoow.investmentapp.application.dto.response;

import java.math.BigDecimal;

public record MarketAssetSettingsResponse(String symbol, String name, BigDecimal targetPercentage,
                                          BigDecimal priceCeiling, boolean contributionEnabled) {
}
