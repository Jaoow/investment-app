package dev.jaoow.investmentapp.application.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

@Data
public class SuggestionItemResponse {
    private String tickerSymbol;
    private String assetName;
    private BigDecimal quantity;
    private BigDecimal unitPrice;
    private BigDecimal estimatedValue;
    /** Value bought by the proportional split of the contribution. */
    private BigDecimal rebalancingValue;
    /** Value bought while redistributing leftover cash, still within the asset gap and class limit. */
    private BigDecimal redistributedValue;
    /**
     * @deprecated Always {@code null}. The order of {@code items} and {@code projectedGapPercentage} are the only
     * ranking information; the key is kept so existing clients do not break.
     */
    @Deprecated
    @JsonInclude(JsonInclude.Include.ALWAYS)
    private BigDecimal score;
    private BigDecimal ceilingPrice;
    private BigDecimal ceilingDistancePercentage;
    private BigDecimal dailyChangePercent;
    private BigDecimal currentPercentage;
    private BigDecimal targetPercentage;
    private BigDecimal projectedGapPercentage;
    private List<String> reasons;
    private String quoteProvider;
    private Instant quoteObservedAt;
}
