package dev.jaoow.investmentapp;

import dev.jaoow.investmentapp.application.model.MarketQuote;
import dev.jaoow.investmentapp.domain.entity.AssetAllocation;
import dev.jaoow.investmentapp.domain.entity.CategoryAllocation;
import dev.jaoow.investmentapp.domain.entity.Portfolio;
import dev.jaoow.investmentapp.domain.entity.PortfolioAssetPreference;
import dev.jaoow.investmentapp.domain.entity.Ticker;
import dev.jaoow.investmentapp.domain.entity.user.User;
import dev.jaoow.investmentapp.domain.model.AssetCategory;
import dev.jaoow.investmentapp.domain.repository.CategoryAllocationRepository;
import dev.jaoow.investmentapp.domain.repository.PortfolioAssetPreferenceRepository;
import dev.jaoow.investmentapp.domain.repository.PortfolioRepository;
import dev.jaoow.investmentapp.domain.repository.TickerRepository;
import dev.jaoow.investmentapp.domain.repository.user.UserRepository;
import dev.jaoow.investmentapp.application.service.MarketQuoteProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class SuggestionIntegrationTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PortfolioRepository portfolioRepository;

    @Autowired
    private TickerRepository tickerRepository;

    @Autowired
    private CategoryAllocationRepository categoryAllocationRepository;

    @Autowired
    private PortfolioAssetPreferenceRepository preferenceRepository;

    @MockBean
    private MarketQuoteProvider marketQuoteProvider;

    private Long portfolioId;

    @BeforeEach
    void setUp() {
        preferenceRepository.deleteAll();
        categoryAllocationRepository.deleteAll();
        portfolioRepository.deleteAll();
        tickerRepository.deleteAll();
        userRepository.deleteAll();

        User owner = new User();
        owner.setName("Owner");
        owner.setEmail("suggestion-owner@example.com");
        owner.setPassword("not-used-in-this-test");
        owner = userRepository.save(owner);

        Portfolio portfolio = new Portfolio();
        portfolio.setName("Suggestion portfolio");
        portfolio.setUser(owner);
        portfolio = portfolioRepository.save(portfolio);
        portfolioId = portfolio.getId();

        Ticker ticker = new Ticker();
        ticker.setSymbol("ABC");
        ticker.setCategory(AssetCategory.EQUITIES);
        tickerRepository.save(ticker);

        CategoryAllocation category = new CategoryAllocation();
        category.setPortfolio(portfolio);
        category.setCategory(AssetCategory.EQUITIES);
        category.setTargetPercentage(new BigDecimal("100.00"));

        AssetAllocation asset = new AssetAllocation();
        asset.setTickerSymbol("ABC");
        asset.setTargetPercentage(new BigDecimal("100.00"));
        asset.setCategoryAllocation(category);
        category.setAssetAllocations(List.of(asset));
        categoryAllocationRepository.save(category);

        PortfolioAssetPreference preference = new PortfolioAssetPreference();
        preference.setPortfolio(portfolio);
        preference.setTickerSymbol("ABC");
        preference.setPriceCeiling(new BigDecimal("100.00"));
        preferenceRepository.save(preference);

        Instant now = Instant.now();
        given(marketQuoteProvider.getQuotes(anyList())).willCallRealMethod();
        given(marketQuoteProvider.getQuote("ABC")).willReturn(new MarketQuote(
                "ABC",
                "ABC Energia",
                new BigDecimal("88.00"),
                "BRL",
                new BigDecimal("-3.00"),
                now,
                now,
                "test-provider"
        ));
    }

    @Test
    @WithMockUser(username = "suggestion-owner@example.com", roles = "USER")
    void rejectsCurrencyThatDoesNotMatchThePortfolioEvenWhenQuotesExist() throws Exception {
        mockMvc.perform(post("/v1/portfolio/{id}/suggestions", portfolioId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":150.00,\"currency\":\"USD\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_CURRENCY"));
    }

    @Test
    @WithMockUser(username = "suggestion-owner@example.com", roles = "USER")
    void excludesAnUnheldAssetWithANonPositiveQuote() throws Exception {
        Instant now = Instant.now();
        given(marketQuoteProvider.getQuote("ABC")).willReturn(new MarketQuote(
                "ABC", "ABC", BigDecimal.ZERO, "BRL", BigDecimal.ZERO, now, now, "test"));
        mockMvc.perform(post("/v1/portfolio/{id}/recommendations/calculate", portfolioId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"investmentAmount\":100}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recommendations").isEmpty())
                .andExpect(jsonPath("$.excludedAssets[0].reason").value(
                        org.hamcrest.Matchers.containsString("Cotação indisponível")));
    }

    @Test
    @WithMockUser(username = "suggestion-owner@example.com", roles = "USER")
    void returnsWholeUnitSuggestionWithExplanationAndResidual() throws Exception {
        mockMvc.perform(post("/v1/portfolio/{id}/suggestions", portfolioId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":150.00,\"currency\":\"BRL\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.requestedAmount").value(150))
                .andExpect(jsonPath("$.allocatedAmount").value(88))
                .andExpect(jsonPath("$.remainingAmount").value(62))
                .andExpect(jsonPath("$.items[0].tickerSymbol").value("ABC"))
                .andExpect(jsonPath("$.items[0].quantity").value(1))
                .andExpect(jsonPath("$.items[0].ceilingDistancePercentage").value(12))
                .andExpect(jsonPath("$.items[0]").value(org.hamcrest.Matchers.hasKey("score")))
                .andExpect(jsonPath("$.items[0].score").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.items[0].projectedGapPercentage").value(100))
                .andExpect(jsonPath("$.items[0].reasons").isArray())
                .andExpect(jsonPath("$.disclaimer").value(org.hamcrest.Matchers.containsString("não constitui consultoria")));
    }

        @Test
        @WithMockUser(username = "suggestion-owner@example.com", roles = "USER")
        void returnsCanonicalRecommendationContractWithDeprecatedLegacyFieldsAsNull() throws Exception {
                mockMvc.perform(post("/v1/portfolio/{id}/recommendations/calculate", portfolioId)
                                                .contentType(MediaType.APPLICATION_JSON)
                                                .content("{\"investmentAmount\":150.00}"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.investmentAmount").value(150))
                                .andExpect(jsonPath("$.allocatedAmount").value(88))
                                .andExpect(jsonPath("$.remainingAmount").value(62))
                                .andExpect(jsonPath("$.recommendations[0].ticker").value("ABC"))
                                .andExpect(jsonPath("$.recommendations[0].assetName").value("ABC Energia"))
                                .andExpect(jsonPath("$.recommendations[0]").value(org.hamcrest.Matchers.allOf(
                                                org.hamcrest.Matchers.hasKey("score"),
                                                org.hamcrest.Matchers.hasKey("recommendationLevel"))))
                                .andExpect(jsonPath("$.recommendations[0].score").value(org.hamcrest.Matchers.nullValue()))
                                .andExpect(jsonPath("$.recommendations[0].recommendationLevel").value(org.hamcrest.Matchers.nullValue()))
                                .andExpect(jsonPath("$.recommendations[0].projectedGapPercentage").value(100))
                                .andExpect(jsonPath("$.recommendations[0].suggestedQuantity").value(1))
                                .andExpect(jsonPath("$.recommendations[0].currentPrice").value(88))
                                .andExpect(jsonPath("$.recommendations[0].dailyVariation").value(-3))
                                .andExpect(jsonPath("$.recommendations[0].explanation").isArray());
        }

    @Test
    @WithMockUser(username = "suggestion-owner@example.com", roles = "USER")
    void ranksAndAllocatesByProjectedGapRegardlessOfDiscountAndDailyChange() throws Exception {
        configureTwoAssets("60", "40", "10", "100");
        mockQuotes("10", "20", "10", "-20");
        assertGapBasedDistribution();

        mockQuotes("10", "-20", "10", "20");
        assertGapBasedDistribution();
    }

    @Test
    @WithMockUser(username = "suggestion-owner@example.com", roles = "USER")
    void usesUnsaturatedCeilingDiscountToBreakEqualGaps() throws Exception {
        configureTwoAssets("50", "50", "20", "50");
        mockQuotes("10", "-20", "10", "20");
        mockMvc.perform(post("/v1/portfolio/{id}/recommendations/calculate", portfolioId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"investmentAmount\":100}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recommendations[0].ticker").value("XYZ"))
                .andExpect(jsonPath("$.recommendations[1].ticker").value("ABC"))
                .andExpect(jsonPath("$.recommendations[0].suggestedAmount").value(50))
                .andExpect(jsonPath("$.recommendations[1].suggestedAmount").value(50));
    }

    @Test
    @WithMockUser(username = "suggestion-owner@example.com", roles = "USER")
    void keepsUnusedCashAsResidualInsteadOfExceedingTheTargetGap() throws Exception {
        configureTwoAssets("50", "50", "60", "50");
        mockQuotes("60", "0", "50", "0");
        mockMvc.perform(post("/v1/portfolio/{id}/recommendations/calculate", portfolioId)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"investmentAmount\":100}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recommendations.length()").value(1))
                .andExpect(jsonPath("$.recommendations[0].ticker").value("XYZ"))
                .andExpect(jsonPath("$.recommendations[0].suggestedAmount").value(50))
                .andExpect(jsonPath("$.recommendations[0].rebalancingAmount").value(50))
                .andExpect(jsonPath("$.recommendations[0].redistributedAmount").value(0))
                .andExpect(jsonPath("$.recommendations[0].explanation").value(
                        org.hamcrest.Matchers.not(org.hamcrest.Matchers.hasItem(
                                org.hamcrest.Matchers.containsString("Redistribuição do saldo")))))
                .andExpect(jsonPath("$.remainingAmount").value(50))
                .andExpect(jsonPath("$.remainingReasonCode").value("NO_GAP_AVAILABLE"))
                .andExpect(jsonPath("$.remainingReason").value(org.hamcrest.Matchers.containsString("gap disponível")))
                .andExpect(jsonPath("$.excludedAssets[0].tickerSymbol").value("ABC"))
                .andExpect(jsonPath("$.excludedAssets[0].reason").value(
                        org.hamcrest.Matchers.containsString("Meta do ativo ou limite da classe")));
    }

    @Test
    @WithMockUser(username = "suggestion-owner@example.com", roles = "USER")
    void keepsTheContributionAsResidualWhenTheOnlyPurchasableAssetHasNoGap() throws Exception {
        configureTwoAssets("60", "40", "10", "9");
        mockQuotes("10", "0", "10", "0");
        mockMvc.perform(post("/v1/portfolio/{id}/movement", portfolioId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tickerSymbol\":\"ABC\",\"quantity\":100,\"price\":10,\"type\":\"BUY\",\"date\":\"2020-01-01\"}"))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/v1/portfolio/{id}/recommendations/calculate", portfolioId)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"investmentAmount\":100}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recommendations").isEmpty())
                .andExpect(jsonPath("$.allocatedAmount").value(0))
                .andExpect(jsonPath("$.remainingAmount").value(100))
                .andExpect(jsonPath("$.remainingReasonCode").value("NO_GAP_AVAILABLE"));
    }

    @Test
    @WithMockUser(username = "suggestion-owner@example.com", roles = "USER")
    void excludesAnAssetAboveItsCeilingEvenWithTheLargestGap() throws Exception {
        configureTwoAssets("60", "40", "9", "100");
        mockQuotes("10", "-20", "10", "20");
        mockMvc.perform(post("/v1/portfolio/{id}/recommendations/calculate", portfolioId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"investmentAmount\":100}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recommendations.length()").value(1))
                .andExpect(jsonPath("$.recommendations[0].ticker").value("XYZ"))
                .andExpect(jsonPath("$.recommendations[0].suggestedAmount").value(40))
                .andExpect(jsonPath("$.remainingAmount").value(60))
                .andExpect(jsonPath("$.excludedAssets[0].tickerSymbol").value("ABC"));
    }

    @Test
    @WithMockUser(username = "suggestion-owner@example.com", roles = "USER")
    void includesAnAssetAboveItsCurrentTargetWhenBelowItsProjectedTarget() throws Exception {
        configureTwoAssets("60", "40", "10", "100");
        mockQuotes("10", "0", "10", "0");
        for (String[] position : List.of(new String[]{"ABC", "7"}, new String[]{"XYZ", "3"})) {
            mockMvc.perform(post("/v1/portfolio/{id}/movement", portfolioId)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"tickerSymbol":"%s","quantity":%s,"price":10,"type":"BUY","date":"2020-01-01"}
                                    """.formatted(position[0], position[1])))
                    .andExpect(status().isCreated());
        }
        mockMvc.perform(post("/v1/portfolio/{id}/recommendations/calculate", portfolioId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"investmentAmount\":100}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recommendations[0].ticker").value("XYZ"))
                .andExpect(jsonPath("$.recommendations[1].ticker").value("ABC"))
                .andExpect(jsonPath("$.recommendations[1].currentAllocation").value(70))
                .andExpect(jsonPath("$.recommendations[1].targetAllocation").value(60))
                .andExpect(jsonPath("$.recommendations[1].projectedGapPercentage").value(25))
                .andExpect(jsonPath("$.recommendations[1].suggestedAmount").value(50));
    }

    @Test
    @WithMockUser(username = "suggestion-owner@example.com", roles = "USER")
    void countsUntargetedPositionsInTheClassAndPortfolio() throws Exception {
        Ticker otherClass = new Ticker();
        otherClass.setSymbol("XYZ");
        otherClass.setCategory(AssetCategory.REAL_ESTATE_FUNDS);
        Ticker untargeted = new Ticker();
        untargeted.setSymbol("OLD");
        untargeted.setCategory(AssetCategory.EQUITIES);
        tickerRepository.saveAll(List.of(otherClass, untargeted));
        mockMvc.perform(put("/v1/portfolio/{id}/assets/XYZ/ceiling", portfolioId)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"priceCeiling\":100}"))
                .andExpect(status().isOk());
        mockMvc.perform(put("/v1/portfolio/{id}/allocations", portfolioId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                [{"category":"EQUITIES","categoryTargetPercentage":50,
                                  "assetAllocations":[{"tickerSymbol":"ABC","targetPercentage":100}]},
                                 {"category":"REAL_ESTATE_FUNDS","categoryTargetPercentage":50,
                                  "assetAllocations":[{"tickerSymbol":"XYZ","targetPercentage":100}]}]
                                """))
                .andExpect(status().isOk());
        mockQuotes("10", "0", "10", "0");
        Instant now = Instant.now();
        given(marketQuoteProvider.getQuote("OLD")).willReturn(new MarketQuote(
                "OLD", "OLD", BigDecimal.TEN, "BRL", BigDecimal.ZERO, now, now, "test"));
        mockMvc.perform(post("/v1/portfolio/{id}/movement", portfolioId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tickerSymbol\":\"OLD\",\"quantity\":10,\"price\":10,\"type\":\"BUY\",\"date\":\"2020-01-01\"}"))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/v1/portfolio/{id}/recommendations/calculate", portfolioId)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"investmentAmount\":100}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recommendations.length()").value(1))
                .andExpect(jsonPath("$.recommendations[0].ticker").value("XYZ"))
                .andExpect(jsonPath("$.recommendations[0].suggestedAmount").value(100));
    }

    @Test
    @WithMockUser(username = "suggestion-owner@example.com", roles = "USER")
    void redistributesWithinAClassWhenAnAssetIsDisabled() throws Exception {
        configureTwoAssets("60", "40", "100", "100");
        mockQuotes("10", "0", "10", "0");
        mockMvc.perform(put("/v1/portfolio/{id}/contribution-eligibility", portfolioId)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"assets\":{\"ABC\":false}}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/v1/portfolio/{id}/recommendations/calculate", portfolioId)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"investmentAmount\":100}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recommendations.length()").value(1))
                .andExpect(jsonPath("$.recommendations[0].ticker").value("XYZ"))
                .andExpect(jsonPath("$.recommendations[0].targetAllocation").value(100))
                .andExpect(jsonPath("$.recommendations[0].suggestedAmount").value(100))
                .andExpect(jsonPath("$.remainingAmount").value(0))
                .andExpect(jsonPath("$.excludedAssets[0].tickerSymbol").value("ABC"));
    }

    @Test
    @WithMockUser(username = "suggestion-owner@example.com", roles = "USER")
    void redistributesAcrossClassesAndExcludesIneligiblePositionsFromTheBase() throws Exception {
        Ticker xyz = new Ticker();
        xyz.setSymbol("XYZ");
        xyz.setCategory(AssetCategory.REAL_ESTATE_FUNDS);
        tickerRepository.save(xyz);
        mockMvc.perform(put("/v1/portfolio/{id}/assets/XYZ/ceiling", portfolioId)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"priceCeiling\":10}"))
                .andExpect(status().isOk());
        mockMvc.perform(put("/v1/portfolio/{id}/allocations", portfolioId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                [{"category":"EQUITIES","categoryTargetPercentage":50,
                                  "assetAllocations":[{"tickerSymbol":"ABC","targetPercentage":100}]},
                                 {"category":"REAL_ESTATE_FUNDS","categoryTargetPercentage":50,
                                  "assetAllocations":[{"tickerSymbol":"XYZ","targetPercentage":100}]}]
                                """))
                .andExpect(status().isOk());
        mockQuotes("10", "0", "10", "0");
        for (String ticker : List.of("ABC", "XYZ")) {
            mockMvc.perform(post("/v1/portfolio/{id}/movement", portfolioId)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"tickerSymbol":"%s","quantity":50,"price":10,"type":"BUY","date":"2020-01-01"}
                                    """.formatted(ticker)))
                    .andExpect(status().isCreated());
        }
        mockMvc.perform(put("/v1/portfolio/{id}/contribution-eligibility", portfolioId)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"assets\":{\"ABC\":false}}"))
                .andExpect(status().isOk());
        assertOnlyXyzReceives("1000", "0");

        mockMvc.perform(put("/v1/portfolio/{id}/assets/ABC/ceiling", portfolioId)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"priceCeiling\":9}"))
                .andExpect(status().isOk());
        mockMvc.perform(put("/v1/portfolio/{id}/contribution-eligibility", portfolioId)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"assets\":{\"ABC\":true}}"))
                .andExpect(status().isOk());
        // ABC enabled but above its ceiling keeps EQUITIES in the target base: XYZ only fills its own gap.
        assertOnlyXyzReceives("500", "500");
        assertEquals(0, categoryAllocationRepository.findByPortfolioId(portfolioId).stream()
                .filter(category -> category.getCategory() == AssetCategory.REAL_ESTATE_FUNDS)
                .findFirst().orElseThrow().getTargetPercentage().compareTo(new BigDecimal("50")));
    }

    @Test
    @WithMockUser(username = "suggestion-owner@example.com", roles = "USER")
    void preservesClassWeightsWhenOnlyPartOfAClassIsEligible() throws Exception {
        Ticker disabled = new Ticker();
        disabled.setSymbol("DEF");
        disabled.setCategory(AssetCategory.EQUITIES);
        Ticker otherClass = new Ticker();
        otherClass.setSymbol("XYZ");
        otherClass.setCategory(AssetCategory.REAL_ESTATE_FUNDS);
        tickerRepository.saveAll(List.of(disabled, otherClass));
        mockMvc.perform(put("/v1/portfolio/{id}/assets/XYZ/ceiling", portfolioId)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"priceCeiling\":10}"))
                .andExpect(status().isOk());
        mockMvc.perform(put("/v1/portfolio/{id}/allocations", portfolioId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                [{"category":"EQUITIES","categoryTargetPercentage":60,
                                  "assetAllocations":[{"tickerSymbol":"ABC","targetPercentage":20},
                                                      {"tickerSymbol":"DEF","targetPercentage":80}]},
                                 {"category":"REAL_ESTATE_FUNDS","categoryTargetPercentage":40,
                                  "assetAllocations":[{"tickerSymbol":"XYZ","targetPercentage":100}]}]
                                """))
                .andExpect(status().isOk());
        mockMvc.perform(put("/v1/portfolio/{id}/contribution-eligibility", portfolioId)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"assets\":{\"DEF\":false}}"))
                .andExpect(status().isOk());
        mockQuotes("10", "0", "10", "0");
        mockMvc.perform(post("/v1/portfolio/{id}/recommendations/calculate", portfolioId)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"investmentAmount\":1000}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recommendations[0].ticker").value("ABC"))
                .andExpect(jsonPath("$.recommendations[0].suggestedAmount").value(600))
                .andExpect(jsonPath("$.recommendations[1].ticker").value("XYZ"))
                .andExpect(jsonPath("$.recommendations[1].suggestedAmount").value(400))
                .andExpect(jsonPath("$.remainingAmount").value(0));
    }

    @Test
    @WithMockUser(username = "suggestion-owner@example.com", roles = "USER")
    void returnsTheFullResidualWhenNoAssetIsEligible() throws Exception {
        configureTwoAssets("60", "40", "9", "9");
        mockQuotes("10", "0", "10", "0");
        mockMvc.perform(post("/v1/portfolio/{id}/recommendations/calculate", portfolioId)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"investmentAmount\":100}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recommendations").isEmpty())
                .andExpect(jsonPath("$.remainingAmount").value(100))
                .andExpect(jsonPath("$.excludedAssets.length()").value(2));
    }

    private void assertOnlyXyzReceives(String amount, String residual) throws Exception {
        mockMvc.perform(post("/v1/portfolio/{id}/recommendations/calculate", portfolioId)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"investmentAmount\":1000}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recommendations.length()").value(1))
                .andExpect(jsonPath("$.recommendations[0].ticker").value("XYZ"))
                .andExpect(jsonPath("$.recommendations[0].suggestedAmount").value(new BigDecimal(amount).intValue()))
                .andExpect(jsonPath("$.remainingAmount").value(new BigDecimal(residual).intValue()));
    }

    private void assertGapBasedDistribution() throws Exception {
        mockMvc.perform(post("/v1/portfolio/{id}/recommendations/calculate", portfolioId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"investmentAmount\":100}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recommendations[0].ticker").value("ABC"))
                .andExpect(jsonPath("$.recommendations[0].suggestedAmount").value(60))
                .andExpect(jsonPath("$.recommendations[0].projectedGapPercentage").value(60))
                .andExpect(jsonPath("$.recommendations[1].ticker").value("XYZ"))
                .andExpect(jsonPath("$.recommendations[1].suggestedAmount").value(40))
                .andExpect(jsonPath("$.recommendations[1].projectedGapPercentage").value(40));
    }

    @Test
    @WithMockUser(username = "suggestion-owner@example.com", roles = "USER")
    void ranksTheRealScenarioByProjectedGapRegardlessOfDailyDropAndDiscount() throws Exception {
        // ticker, quote, ceiling, daily change, target in the class (= projected gap in p.p.).
        String[][] rows = {
                {"TASA4", "4.36", "10.00", "-4.60", "0.02"},
                {"CSUD3", "13.17", "21.00", "-3.80", "0.10"},
                {"KEPL3", "7.54", "12.00", "0", "1.62"},
                {"VAMO3", "2.64", "10.00", "-0.75", "0.03"},
                {"PSSA3", "40.44", "52.00", "0", "3.32"},
                {"PRIO3", "55.01", "62.00", "0", "0.43"},
                {"ITUB4", "37.94", "40.00", "0", "3.48"},
                {"CPLE3", "14.80", "15.00", "-0.27", "2.98"},
        };
        Instant now = Instant.now();
        StringBuilder assets = new StringBuilder("{\"tickerSymbol\":\"ABC\",\"targetPercentage\":88.02}");
        for (String[] row : rows) {
            Ticker ticker = new Ticker();
            ticker.setSymbol(row[0]);
            ticker.setCategory(AssetCategory.EQUITIES);
            tickerRepository.save(ticker);
            mockMvc.perform(put("/v1/portfolio/{id}/assets/{ticker}/ceiling", portfolioId, row[0])
                            .contentType(MediaType.APPLICATION_JSON).content("{\"priceCeiling\":" + row[2] + "}"))
                    .andExpect(status().isOk());
            given(marketQuoteProvider.getQuote(row[0])).willReturn(new MarketQuote(
                    row[0], row[0], new BigDecimal(row[1]), "BRL", new BigDecimal(row[3]), now, now, "test"));
            assets.append(",{\"tickerSymbol\":\"").append(row[0]).append("\",\"targetPercentage\":").append(row[4]).append('}');
        }
        mockMvc.perform(put("/v1/portfolio/{id}/allocations", portfolioId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("[{\"category\":\"EQUITIES\",\"categoryTargetPercentage\":100,\"assetAllocations\":["
                                + assets + "]}]"))
                .andExpect(status().isOk());
        // 1,000 ABC at 88.02 sit exactly on target; with 11,980 the projected total is 100,000 (1 p.p. = 1,000).
        given(marketQuoteProvider.getQuote("ABC")).willReturn(new MarketQuote(
                "ABC", "ABC", new BigDecimal("88.02"), "BRL", BigDecimal.ZERO, now, now, "test"));
        mockMvc.perform(post("/v1/portfolio/{id}/movement", portfolioId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tickerSymbol\":\"ABC\",\"quantity\":1000,\"price\":88.02,\"type\":\"BUY\",\"date\":\"2020-01-01\"}"))
                .andExpect(status().isCreated());

        String body = mockMvc.perform(post("/v1/portfolio/{id}/recommendations/calculate", portfolioId)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"investmentAmount\":11980}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        List<String> order = com.jayway.jsonpath.JsonPath.read(body, "$.recommendations[*].ticker");
        // VAMO3 (0.03) and TASA4 (0.02) share the 0.10 p.p. band; VAMO3 has the larger discount and stays ahead.
        org.junit.jupiter.api.Assertions.assertEquals(
                List.of("ITUB4", "PSSA3", "CPLE3", "KEPL3", "PRIO3", "CSUD3", "VAMO3", "TASA4"), order);
        List<Number> gaps = com.jayway.jsonpath.JsonPath.read(body, "$.recommendations[*].projectedGapPercentage");
        org.junit.jupiter.api.Assertions.assertEquals(
                List.of("3.48", "3.32", "2.98", "1.62", "0.43", "0.10", "0.03", "0.02"),
                gaps.stream().map(gap -> new BigDecimal(gap.toString()).setScale(2, java.math.RoundingMode.HALF_UP)
                        .toPlainString()).toList());
        java.util.function.Function<String, BigDecimal> amountOf = ticker -> new BigDecimal(
                com.jayway.jsonpath.JsonPath.read(body,
                        "$.recommendations[?(@.ticker == '" + ticker + "')].suggestedAmount").toString()
                        .replaceAll("[\\[\\]]", ""));
        for (String larger : List.of("ITUB4", "PSSA3")) {
            for (String smaller : List.of("TASA4", "VAMO3")) {
                org.junit.jupiter.api.Assertions.assertTrue(amountOf.apply(larger).compareTo(amountOf.apply(smaller)) > 0,
                        larger + " should receive more than " + smaller);
            }
        }
        List<String> explanations = com.jayway.jsonpath.JsonPath.read(body, "$.recommendations[*].explanation[*]");
        org.junit.jupiter.api.Assertions.assertTrue(
                explanations.stream().noneMatch(text -> text.toLowerCase().matches(".*(prioridade|queda|score).*")));
        List<Object> legacy = com.jayway.jsonpath.JsonPath.read(body,
                "$.recommendations[*]['score','recommendationLevel']");
        org.junit.jupiter.api.Assertions.assertTrue(legacy.stream()
                .allMatch(item -> ((java.util.Map<?, ?>) item).values().stream().allMatch(java.util.Objects::isNull)));
        BigDecimal allocated = BigDecimal.ZERO;
        for (String[] row : rows) {
            BigDecimal value = amountOf.apply(row[0]);
            allocated = allocated.add(value);
            org.junit.jupiter.api.Assertions.assertTrue(value.compareTo(new BigDecimal(row[4]).multiply(new BigDecimal("1000"))) <= 0,
                    row[0] + " received more than its gap");
        }
        org.junit.jupiter.api.Assertions.assertEquals(0, new BigDecimal(com.jayway.jsonpath.JsonPath.read(body,
                "$.remainingAmount").toString()).compareTo(new BigDecimal("11980").subtract(allocated)));
    }

    private void configureTwoAssets(String abcTarget, String xyzTarget, String abcCeiling, String xyzCeiling) throws Exception {
        Ticker xyz = new Ticker();
        xyz.setSymbol("XYZ");
        xyz.setCategory(AssetCategory.EQUITIES);
        tickerRepository.save(xyz);
        for (String[] setting : List.of(new String[]{"ABC", abcCeiling}, new String[]{"XYZ", xyzCeiling})) {
            mockMvc.perform(put("/v1/portfolio/{id}/assets/{ticker}/ceiling", portfolioId, setting[0])
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"priceCeiling\":" + setting[1] + "}"))
                    .andExpect(status().isOk());
        }
        mockMvc.perform(put("/v1/portfolio/{id}/allocations", portfolioId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                [{"category":"EQUITIES","categoryTargetPercentage":100,
                                "assetAllocations":[{"tickerSymbol":"ABC","targetPercentage":%s},
                                {"tickerSymbol":"XYZ","targetPercentage":%s}]}]
                                """.formatted(abcTarget, xyzTarget)))
                .andExpect(status().isOk());
    }

    private void mockQuotes(String abcPrice, String abcChange, String xyzPrice, String xyzChange) {
        Instant now = Instant.now();
        given(marketQuoteProvider.getQuote("ABC")).willReturn(new MarketQuote(
                "ABC", "ABC", new BigDecimal(abcPrice), "BRL", new BigDecimal(abcChange), now, now, "test"));
        given(marketQuoteProvider.getQuote("XYZ")).willReturn(new MarketQuote(
                "XYZ", "XYZ", new BigDecimal(xyzPrice), "BRL", new BigDecimal(xyzChange), now, now, "test"));
    }

        @Test
        @WithMockUser(username = "suggestion-owner@example.com", roles = "USER")
        void returnsStandardErrorEnvelopeForInvalidRecommendationRequest() throws Exception {
                mockMvc.perform(post("/v1/portfolio/{id}/recommendations/calculate", portfolioId)
                                                .contentType(MediaType.APPLICATION_JSON)
                                                .content("{\"investmentAmount\":0}"))
                                .andExpect(status().isBadRequest())
                                .andExpect(jsonPath("$.timestamp").isNotEmpty())
                                .andExpect(jsonPath("$.status").value(400))
                                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                                .andExpect(jsonPath("$.message").value("Request validation failed."))
                                .andExpect(jsonPath("$.details.investmentAmount").isNotEmpty());
        }

        @Test
        void returnsStandardErrorEnvelopeForUnauthenticatedRequests() throws Exception {
                mockMvc.perform(get("/v1/portfolio"))
                                .andExpect(status().isUnauthorized())
                                .andExpect(jsonPath("$.timestamp").isNotEmpty())
                                .andExpect(jsonPath("$.status").value(401))
                                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"))
                                .andExpect(jsonPath("$.details.path").value("/v1/portfolio"));
        }

    @Test
    @WithMockUser(username = "intruder@example.com", roles = "USER")
    void rejectsSuggestionsForAnotherUsersPortfolio() throws Exception {
        mockMvc.perform(post("/v1/portfolio/{id}/suggestions", portfolioId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":150.00,\"currency\":\"BRL\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/v1/portfolio/{id}/recommendations/calculate", portfolioId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"investmentAmount\":150.00}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "suggestion-owner@example.com", roles = "USER")
    void excludesAnUnheldAssetWhenItsMarketQuoteIsStale() throws Exception {
        Instant old = Instant.now().minusSeconds(3600);
        given(marketQuoteProvider.getQuote("ABC")).willReturn(new MarketQuote(
                "ABC",
                "ABC Energia",
                new BigDecimal("88.00"),
                "BRL",
                new BigDecimal("-3.00"),
                old,
                old,
                "test-provider"
        ));

        mockMvc.perform(post("/v1/portfolio/{id}/suggestions", portfolioId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":150.00,\"currency\":\"BRL\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty())
                .andExpect(jsonPath("$.excludedAssets[0].reason").value(
                        org.hamcrest.Matchers.containsString("Cotação indisponível")));
    }

    @Test
    @WithMockUser(username = "suggestion-owner@example.com", roles = "USER")
    void continuesWithOtherUnheldAssetsWhenOneQuoteIsStale() throws Exception {
        configureTwoAssets("50", "50", "100", "100");
        mockQuotes("10", "0", "10", "0");
        Instant old = Instant.now().minusSeconds(3600);
        given(marketQuoteProvider.getQuote("ABC")).willReturn(new MarketQuote(
                "ABC", "ABC", BigDecimal.TEN, "BRL", BigDecimal.ZERO, old, old, "test"));
        mockMvc.perform(post("/v1/portfolio/{id}/recommendations/calculate", portfolioId)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"investmentAmount\":100}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recommendations.length()").value(1))
                .andExpect(jsonPath("$.recommendations[0].ticker").value("XYZ"))
                .andExpect(jsonPath("$.recommendations[0].suggestedAmount").value(50))
                .andExpect(jsonPath("$.remainingAmount").value(50))
                .andExpect(jsonPath("$.excludedAssets[0].tickerSymbol").value("ABC"));
    }

    @Test
    @WithMockUser(username = "suggestion-owner@example.com", roles = "USER")
    void blocksSimulationWhenAFormerlyHeldDisabledAssetHasAStaleQuote() throws Exception {
        mockMvc.perform(post("/v1/portfolio/{id}/movement", portfolioId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tickerSymbol\":\"ABC\",\"quantity\":1,\"price\":88,\"type\":\"BUY\",\"date\":\"2020-01-01\"}"))
                .andExpect(status().isCreated());
        mockMvc.perform(put("/v1/portfolio/{id}/contribution-eligibility", portfolioId)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"assets\":{\"ABC\":false}}"))
                .andExpect(status().isOk());
        Instant old = Instant.now().minusSeconds(3600);
        given(marketQuoteProvider.getQuote("ABC")).willReturn(new MarketQuote(
                "ABC", "ABC", new BigDecimal("88"), "BRL", BigDecimal.ZERO, old, old, "test"));
        mockMvc.perform(post("/v1/portfolio/{id}/recommendations/calculate", portfolioId)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"investmentAmount\":100}"))
                .andExpect(status().isServiceUnavailable());
    }

    @Test
    @WithMockUser(username = "suggestion-owner@example.com", roles = "USER")
    void listsEveryHeldTickerWithoutAValidQuoteAndNeverInventsAPrice() throws Exception {
        configureTwoAssets("50", "50", "100", "100");
        mockQuotes("10", "0", "10", "0");
        for (String ticker : List.of("ABC", "XYZ")) {
            mockMvc.perform(post("/v1/portfolio/{id}/movement", portfolioId)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"tickerSymbol":"%s","quantity":1,"price":10,"type":"BUY","date":"2020-01-01"}
                                    """.formatted(ticker)))
                    .andExpect(status().isCreated());
        }
        Instant old = Instant.now().minusSeconds(3600);
        given(marketQuoteProvider.getQuote("ABC")).willReturn(new MarketQuote(
                "ABC", "ABC", BigDecimal.TEN, "BRL", BigDecimal.ZERO, old, old, "test"));
        given(marketQuoteProvider.getQuote("XYZ")).willThrow(
                new dev.jaoow.investmentapp.application.exception.MarketDataUnavailableException("No quote for XYZ."));

        mockMvc.perform(post("/v1/portfolio/{id}/recommendations/calculate", portfolioId)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"investmentAmount\":100}"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("MARKET_DATA_UNAVAILABLE"))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.allOf(
                        org.hamcrest.Matchers.containsString("ABC"), org.hamcrest.Matchers.containsString("XYZ"))))
                .andExpect(jsonPath("$.details.tickers").value(org.hamcrest.Matchers.contains("ABC", "XYZ")))
                .andExpect(jsonPath("$.recommendations").doesNotExist());
    }

    @Test
    @WithMockUser(username = "suggestion-owner@example.com", roles = "USER")
    void storesCeilingPerPortfolioAndValidatesPositivePrice() throws Exception {
        mockMvc.perform(put("/v1/portfolio/{id}/assets/ABC/ceiling", portfolioId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"priceCeiling\":120.00}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tickerSymbol").value("ABC"))
                .andExpect(jsonPath("$.priceCeiling").value(120));

        mockMvc.perform(put("/v1/portfolio/{id}/assets/ABC/ceiling", portfolioId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"priceCeiling\":0}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(username = "suggestion-owner@example.com", roles = "USER")
    void acceptsPartialCategoryTargets() throws Exception {
                mockMvc.perform(post("/v1/portfolio/{id}/allocations", portfolioId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                [{
                                  "category":"EQUITIES",
                                  "categoryTargetPercentage":50.00,
                                  "assetAllocations":[{"tickerSymbol":"ABC","targetPercentage":100.00}]
                                }]
                                """))
                .andExpect(status().isCreated());

        assertEquals(1, categoryAllocationRepository.findByPortfolioId(portfolioId).size());
        assertEquals(0, categoryAllocationRepository.findByPortfolioId(portfolioId).getFirst()
                .getTargetPercentage().compareTo(new BigDecimal("50.00")));
    }

    @Test
    @WithMockUser(username = "suggestion-owner@example.com", roles = "USER")
    void acceptsGoalsForEveryFrontendAssetClass() throws Exception {
        Ticker etf = new Ticker();
        etf.setSymbol("ETF1");
        etf.setCategory(AssetCategory.ETFS);
        Ticker fixedIncome = new Ticker();
        fixedIncome.setSymbol("FIX1");
        fixedIncome.setCategory(AssetCategory.FIXED_INCOME);
        Ticker treasury = new Ticker();
        treasury.setSymbol("TRE1");
        treasury.setCategory(AssetCategory.TREASURY);
        tickerRepository.saveAll(List.of(etf, fixedIncome, treasury));

        mockMvc.perform(put("/v1/portfolio/{id}/allocations", portfolioId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                [
                                  {"category":"EQUITIES","categoryTargetPercentage":40,"assetAllocations":[{"tickerSymbol":"ABC","targetPercentage":100}]},
                                  {"category":"ETFS","categoryTargetPercentage":20,"assetAllocations":[{"tickerSymbol":"ETF1","targetPercentage":100}]},
                                  {"category":"FIXED_INCOME","categoryTargetPercentage":20,"assetAllocations":[{"tickerSymbol":"FIX1","targetPercentage":100}]},
                                  {"category":"TREASURY","categoryTargetPercentage":20,"assetAllocations":[{"tickerSymbol":"TRE1","targetPercentage":100}]}
                                ]
                                """))
                .andExpect(status().isOk());

        assertEquals(4, categoryAllocationRepository.findByPortfolioId(portfolioId).size());
    }

        @Test
        @WithMockUser(username = "suggestion-owner@example.com", roles = "USER")
        void returnsServerAggregatedClassesAndClassDetails() throws Exception {
                mockMvc.perform(get("/v1/portfolio/{id}/overview", portfolioId))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.portfolioId").value(portfolioId))
                        .andExpect(jsonPath("$.assetsCount").value(0))
                        .andExpect(jsonPath("$.assets").isEmpty())
                        .andExpect(jsonPath("$.classes.length()").value(7));

                mockMvc.perform(get("/v1/portfolio/{id}/classes", portfolioId))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.length()").value(7))
                                .andExpect(jsonPath("$[?(@.id == 'equities')].targetPercentage").value(100.0));

                mockMvc.perform(get("/v1/portfolio/{id}/classes/equities", portfolioId))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.summary.name").value("Ações"))
                                .andExpect(jsonPath("$.summary.assetsCount").value(0))
                                .andExpect(jsonPath("$.assets").isEmpty());

                mockMvc.perform(get("/v1/portfolio/{id}/assets/MISSING", portfolioId))
                        .andExpect(status().isNotFound())
                        .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));
        }
}
