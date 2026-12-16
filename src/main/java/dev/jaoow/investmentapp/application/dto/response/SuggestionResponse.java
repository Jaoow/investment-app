package dev.jaoow.investmentapp.application.dto.response;

import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Data
public class SuggestionResponse {
    private BigDecimal requestedAmount;
    private BigDecimal allocatedAmount;
    private BigDecimal remainingAmount;
    /** {@code ResidualReason} name explaining why cash remains; {@code null} when nothing remains. */
    private String remainingReasonCode;
    private String remainingReason;
    private String currency;
    private List<SuggestionItemResponse> items;
    private List<ExcludedSuggestionResponse> excludedAssets;
    private boolean configurationRequired;
    private String configurationMessage;
    private String disclaimer;
}
