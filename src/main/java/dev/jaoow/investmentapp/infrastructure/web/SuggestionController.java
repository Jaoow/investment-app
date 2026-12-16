package dev.jaoow.investmentapp.infrastructure.web;

import dev.jaoow.investmentapp.application.dto.request.SuggestionRequest;
import dev.jaoow.investmentapp.application.dto.request.RecommendationCalculationRequest;
import dev.jaoow.investmentapp.application.dto.response.RecommendationCalculationResponse;
import dev.jaoow.investmentapp.application.dto.response.SuggestionResponse;
import dev.jaoow.investmentapp.application.service.recommendation.SuggestionService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/v1/portfolio/{portfolioId}")
public class SuggestionController {

    private final SuggestionService suggestionService;

    public SuggestionController(SuggestionService suggestionService) {
        this.suggestionService = suggestionService;
    }

    @PostMapping("/suggestions")
    public SuggestionResponse suggest(
            @PathVariable Long portfolioId,
            @Valid @RequestBody SuggestionRequest request) {
        return suggestionService.suggest(portfolioId, request);
    }

    @PostMapping("/recommendations/calculate")
    public RecommendationCalculationResponse calculateRecommendations(
            @PathVariable Long portfolioId,
            @Valid @RequestBody RecommendationCalculationRequest request) {
        SuggestionRequest suggestionRequest = new SuggestionRequest();
        suggestionRequest.setAmount(request.investmentAmount());
        suggestionRequest.setCurrency(null);
        SuggestionResponse result = suggestionService.suggest(portfolioId, suggestionRequest);

        var recommendations = result.getItems().stream().map(item -> new RecommendationCalculationResponse.Recommendation(
                    item.getTickerSymbol(),
                    item.getAssetName(),
                    null,
                    null,
                    item.getEstimatedValue(),
                    item.getRebalancingValue(),
                    item.getRedistributedValue(),
                    item.getQuantity(),
                    item.getCurrentPercentage(),
                    item.getTargetPercentage(),
                    item.getProjectedGapPercentage(),
                    item.getUnitPrice(),
                    item.getCeilingPrice(),
                    item.getDailyChangePercent(),
                    item.getReasons(),
                    item.getQuoteProvider(),
                    item.getQuoteObservedAt())).toList();

        return new RecommendationCalculationResponse(
                result.getRequestedAmount(),
                result.getAllocatedAmount(),
                result.getRemainingAmount(),
                result.getRemainingReasonCode(),
                result.getRemainingReason(),
                recommendations,
                result.getExcludedAssets(),
                result.isConfigurationRequired(),
                result.getConfigurationMessage(),
                result.getDisclaimer());
    }
}
