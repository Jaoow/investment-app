package dev.jaoow.investmentapp.infrastructure.web;

import dev.jaoow.investmentapp.application.dto.request.AssetMovementRequest;
import dev.jaoow.investmentapp.application.dto.response.AssetMovementResponse;
import dev.jaoow.investmentapp.application.dto.response.MarketPortfolioOverview;
import dev.jaoow.investmentapp.application.dto.request.MarketAssetSettingsRequest;
import dev.jaoow.investmentapp.application.dto.response.MarketAssetSettingsResponse;
import dev.jaoow.investmentapp.application.model.MarketSearchPage;
import dev.jaoow.investmentapp.application.service.MarketPortfolioService;
import jakarta.validation.Valid;
import org.springframework.data.web.PagedModel;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/v1/portfolio/{portfolioId}/market-account")
public class MarketPortfolioController {
    private final MarketPortfolioService service;

    public MarketPortfolioController(MarketPortfolioService service) {
        this.service = service;
    }

    @PostMapping("/{marketCode}")
    public MarketAccount open(@PathVariable Long portfolioId, @PathVariable String marketCode) {
        return new MarketAccount(service.openMarket(portfolioId, marketCode));
    }

    @GetMapping("/overview")
    public MarketPortfolioOverview overview(@PathVariable Long portfolioId) {
        return service.overview(portfolioId);
    }

    @GetMapping("/search")
    public MarketSearchPage search(@PathVariable Long portfolioId, @RequestParam String query,
                                   @RequestParam(defaultValue = "0") int page,
                                   @RequestParam(defaultValue = "20") int size) {
        return service.search(portfolioId, query, page, size);
    }

    @GetMapping("/settings")
    public List<MarketAssetSettingsResponse> settings(@PathVariable Long portfolioId) {
        return service.settings(portfolioId);
    }

    @PutMapping("/settings")
    public List<MarketAssetSettingsResponse> saveSettings(@PathVariable Long portfolioId,
                                                         @Valid @RequestBody MarketAssetSettingsRequest request) {
        return service.saveSettings(portfolioId, request);
    }

    @PostMapping("/movements")
    @ResponseStatus(HttpStatus.CREATED)
    public AssetMovementResponse createMovement(@PathVariable Long portfolioId, @Valid @RequestBody AssetMovementRequest request) {
        return service.createMovement(portfolioId, request);
    }

    @PutMapping("/movements/{movementId}")
    public AssetMovementResponse updateMovement(@PathVariable Long portfolioId, @PathVariable Long movementId,
                                                @Valid @RequestBody AssetMovementRequest request) {
        return service.updateMovement(portfolioId, movementId, request);
    }

    @GetMapping("/movements")
    public PagedModel<AssetMovementResponse> listMovements(@PathVariable Long portfolioId,
                                                           @RequestParam(defaultValue = "0") int page) {
        return service.listMovements(portfolioId, page);
    }

    @DeleteMapping("/movements/{movementId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteMovement(@PathVariable Long portfolioId, @PathVariable Long movementId) {
        service.deleteMovement(portfolioId, movementId);
    }

    record MarketAccount(Long portfolioId) {
    }
}
