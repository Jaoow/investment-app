package dev.jaoow.investmentapp;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.jaoow.investmentapp.application.model.MarketQuote;
import dev.jaoow.investmentapp.application.model.MarketSearchPage;
import dev.jaoow.investmentapp.application.model.MarketTicker;
import dev.jaoow.investmentapp.application.service.MarketDataProvider;
import dev.jaoow.investmentapp.application.service.MarketQuoteLoader;
import dev.jaoow.investmentapp.application.service.MarketDataProviders;
import dev.jaoow.investmentapp.application.exception.MarketDataUnavailableException;
import dev.jaoow.investmentapp.domain.entity.Portfolio;
import dev.jaoow.investmentapp.domain.entity.user.User;
import dev.jaoow.investmentapp.domain.repository.PortfolioRepository;
import dev.jaoow.investmentapp.domain.repository.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@Import(MarketAccountFlowIntegrationTests.ProviderConfig.class)
class MarketAccountFlowIntegrationTests {
    @Autowired private MockMvc mvc;
    @Autowired private UserRepository users;
    @Autowired private PortfolioRepository portfolios;
    @Autowired private ObjectMapper json;
    @SpyBean private MarketQuoteLoader quoteLoader;
    @SpyBean private MarketDataProviders providers;
    private Long rootId;

    @BeforeEach
    void setUp() {
        User user = new User();
        user.setName("Market owner");
        user.setEmail("flow-owner@example.test");
        user.setPassword("unused");
        user = users.save(user);
        Portfolio root = new Portfolio();
        root.setUser(user);
        root.setName("My portfolio");
        rootId = portfolios.saveAndFlush(root).getId();
    }

    @Test
    @WithMockUser(username = "flow-owner@example.test", roles = "USER")
    void buysSellsAndTracksPositionsWithoutMixingWithBrazil() throws Exception {
        String created = mvc.perform(post("/v1/portfolio/{id}/market-account/US", rootId))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        long accountId = json.readTree(created).get("portfolioId").asLong();
        mvc.perform(post("/v1/portfolio/{id}/market-account/US", rootId))
                .andExpect(status().isOk()).andExpect(jsonPath("$.portfolioId").value(accountId));
        mvc.perform(get("/v1/portfolio/{id}/market-account/search", accountId).param("query", "apple"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.tickers[0].symbol").value("AAPL"));
        String purchase = mvc.perform(post("/v1/portfolio/{id}/market-account/movements", accountId).contentType("application/json")
                        .content("{\"tickerSymbol\":\"aapl\",\"quantity\":2,\"price\":100,\"operationCost\":2,\"date\":\"2026-01-01\",\"type\":\"BUY\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.tickerSymbol").value("AAPL"))
                .andReturn().getResponse().getContentAsString();
        long purchaseId = json.readTree(purchase).get("id").asLong();
        String sale = mvc.perform(post("/v1/portfolio/{id}/market-account/movements", accountId).contentType("application/json")
                        .content("{\"tickerSymbol\":\"AAPL\",\"quantity\":0.5,\"price\":110,\"date\":\"2026-01-02\",\"type\":\"SELL\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long saleId = json.readTree(sale).get("id").asLong();
        mvc.perform(get("/v1/portfolio/{id}/market-account/overview", accountId))
                .andExpect(status().isOk()).andExpect(jsonPath("$.currency").value("USD"))
                .andExpect(jsonPath("$.positions", hasSize(1)))
                .andExpect(jsonPath("$.positions[0].quantity").value(1.5))
                .andExpect(jsonPath("$.positions[0].averagePrice").value(101))
                .andExpect(jsonPath("$.invested").value(151.5))
                .andExpect(jsonPath("$.value").value(225))
                .andExpect(jsonPath("$.profit").value(73.5));
        mvc.perform(get("/v1/portfolio/{id}/market-account/movements", accountId))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content", hasSize(2)));
        mvc.perform(post("/v1/portfolio/{id}/market-account/movements", accountId).contentType("application/json")
                        .content("{\"tickerSymbol\":\"AAPL\",\"quantity\":2,\"price\":100,\"date\":\"2026-01-03\",\"type\":\"SELL\"}"))
                .andExpect(status().isUnprocessableEntity());
        mvc.perform(post("/v1/portfolio/{id}/movement", accountId).contentType("application/json")
                        .content("{\"tickerSymbol\":\"AAPL\",\"quantity\":1,\"price\":100,\"date\":\"2026-01-03\",\"type\":\"BUY\"}"))
                .andExpect(status().is4xxClientError());
        mvc.perform(get("/v1/portfolio/{id}/summary", rootId))
                .andExpect(status().isOk()).andExpect(jsonPath("$.assetSummaries", hasSize(0)));
        mvc.perform(put("/v1/portfolio/{id}/market-account/movements/{movementId}", accountId, purchaseId)
                        .contentType("application/json")
                        .content("{\"tickerSymbol\":\"AAPL\",\"quantity\":0.25,\"price\":100,\"date\":\"2026-01-01\",\"type\":\"BUY\"}"))
                .andExpect(status().isUnprocessableEntity());
        mvc.perform(put("/v1/portfolio/{id}/market-account/movements/{movementId}", accountId, purchaseId)
                        .contentType("application/json")
                        .content("{\"tickerSymbol\":\"AAPL\",\"quantity\":3,\"price\":90,\"operationCost\":2,\"date\":\"2026-01-01\",\"type\":\"BUY\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.quantity").value(3));
        mvc.perform(get("/v1/portfolio/{id}/market-account/overview", accountId))
                .andExpect(status().isOk()).andExpect(jsonPath("$.positions[0].quantity").value(2.5));
        mvc.perform(delete("/v1/portfolio/{id}/market-account/movements/{movementId}", accountId, purchaseId))
                .andExpect(status().isUnprocessableEntity());
        mvc.perform(delete("/v1/portfolio/{id}/market-account/movements/{movementId}", accountId, saleId))
                .andExpect(status().isNoContent());
        mvc.perform(get("/v1/portfolio/{id}/market-account/overview", accountId))
                .andExpect(status().isOk()).andExpect(jsonPath("$.positions[0].quantity").value(3));
        mvc.perform(delete("/v1/portfolio/{id}", rootId)).andExpect(status().isNoContent());
    }

    @Test
    @WithMockUser(username = "other@example.test", roles = "USER")
    void otherUsersCannotCreateMarketAccount() throws Exception {
        mvc.perform(post("/v1/portfolio/{id}/market-account/US", rootId)).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "flow-owner@example.test", roles = "USER")
    void showsPositionsWithoutInventingValuesWhenQuotesAreUnavailable() throws Exception {
        String created = mvc.perform(post("/v1/portfolio/{id}/market-account/US", rootId))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        long accountId = json.readTree(created).get("portfolioId").asLong();
        String purchase = mvc.perform(post("/v1/portfolio/{id}/market-account/movements", accountId).contentType("application/json")
                        .content("{\"tickerSymbol\":\"AAPL\",\"quantity\":2,\"price\":100,\"date\":\"2026-01-01\",\"type\":\"BUY\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long purchaseId = json.readTree(purchase).get("id").asLong();
        doThrow(new MarketDataUnavailableException("Provider unavailable"))
                .when(quoteLoader).loadReferenceForMarket(org.mockito.ArgumentMatchers.eq("US"),
                        org.mockito.ArgumentMatchers.anyCollection());
        doThrow(new MarketDataUnavailableException("Provider disabled")).when(providers).forMarket("US");
        mvc.perform(post("/v1/portfolio/{id}/market-account/US", rootId))
                .andExpect(status().isOk()).andExpect(jsonPath("$.portfolioId").value(accountId));
        mvc.perform(post("/v1/portfolio/{id}/market-account/movements", accountId).contentType("application/json")
                        .content("{\"tickerSymbol\":\" aapl \",\"quantity\":0.5,\"price\":110,\"date\":\"2026-01-02\",\"type\":\"SELL\"}"))
                .andExpect(status().isCreated());
        mvc.perform(put("/v1/portfolio/{id}/market-account/movements/{movementId}", accountId, purchaseId)
                        .contentType("application/json")
                        .content("{\"tickerSymbol\":\"aapl\",\"quantity\":3,\"price\":100,\"date\":\"2026-01-01\",\"type\":\"BUY\"}"))
                .andExpect(status().isOk());
        mvc.perform(put("/v1/portfolio/{id}/market-account/settings", accountId).contentType("application/json")
                        .content("{\"assets\":[{\"symbol\":\"aapl\",\"targetPercentage\":50,\"priceCeiling\":200,\"contributionEnabled\":true}]}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].targetPercentage").value(50));
        mvc.perform(post("/v1/portfolio/{id}/market-account/movements", accountId).contentType("application/json")
                        .content("{\"tickerSymbol\":\"MSFT\",\"quantity\":1,\"price\":100,\"date\":\"2026-01-01\",\"type\":\"BUY\"}"))
                .andExpect(status().isServiceUnavailable());
        mvc.perform(get("/v1/portfolio/{id}/market-account/overview", accountId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.invested").value(250))
                .andExpect(jsonPath("$.value", nullValue()))
                .andExpect(jsonPath("$.profit", nullValue()))
                .andExpect(jsonPath("$.quoteError").isNotEmpty())
                .andExpect(jsonPath("$.positions[0].symbol").value("AAPL"))
                .andExpect(jsonPath("$.positions[0].quantity").value(2.5))
                .andExpect(jsonPath("$.positions[0].price", nullValue()));
    }

    @Test
    @WithMockUser(username = "other@example.test", roles = "USER")
    void otherUsersCannotReadOrChangeMarketSettings() throws Exception {
        Portfolio root = portfolios.findById(rootId).orElseThrow();
        Portfolio child = new Portfolio();
        child.setName("Foreign");
        child.setUser(root.getUser());
        child.setMarketCode("US");
        child.setParentPortfolioId(rootId);
        long accountId = portfolios.saveAndFlush(child).getId();
        mvc.perform(get("/v1/portfolio/{id}/market-account/settings", accountId))
                .andExpect(status().isForbidden());
        mvc.perform(put("/v1/portfolio/{id}/market-account/settings", accountId).contentType("application/json")
                        .content("{\"assets\":[]}"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/v1/portfolio/{id}/rebalance/sales", accountId).contentType("application/json")
                        .content("{\"mode\":\"REALLOCATION\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "flow-owner@example.test", roles = "USER")
    void managesTargetsAndSimulatesContributionsAndRebalancingInMarketCurrency() throws Exception {
        String created = mvc.perform(post("/v1/portfolio/{id}/market-account/US", rootId))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        long accountId = json.readTree(created).get("portfolioId").asLong();
        mvc.perform(put("/v1/portfolio/{id}/market-account/settings", accountId).contentType("application/json")
                        .content("{\"assets\":[{\"symbol\":\"AAPL\",\"targetPercentage\":100,\"contributionEnabled\":true}]}"))
                .andExpect(status().isOk());
        mvc.perform(post("/v1/portfolio/{id}/rebalance/sales", accountId).contentType("application/json")
                        .content("{\"mode\":\"REALLOCATION\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.saleAmount").value(0));
        mvc.perform(post("/v1/portfolio/{id}/market-account/movements", accountId).contentType("application/json")
                        .content("{\"tickerSymbol\":\"AAPL\",\"quantity\":4,\"price\":100,\"date\":\"2026-01-01\",\"type\":\"BUY\"}"))
                .andExpect(status().isCreated());
        String settings = "{\"assets\":[{\"symbol\":\"AAPL\",\"targetPercentage\":50,\"priceCeiling\":200,\"contributionEnabled\":true},"
                + "{\"symbol\":\"MSFT\",\"targetPercentage\":50,\"priceCeiling\":200,\"contributionEnabled\":true}]}";
        mvc.perform(put("/v1/portfolio/{id}/market-account/settings", accountId)
                        .contentType("application/json").content(settings))
                .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(2)));
        mvc.perform(get("/v1/portfolio/{id}/market-account/settings", accountId))
                .andExpect(status().isOk()).andExpect(jsonPath("$[1].symbol").value("MSFT"));
        mvc.perform(post("/v1/portfolio/{id}/suggestions", accountId).contentType("application/json")
                        .content("{\"amount\":600,\"currency\":\"USD\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.currency").value("USD"))
                .andExpect(jsonPath("$.items[0].tickerSymbol").value("MSFT"))
                .andExpect(jsonPath("$.items[0].quantity").value(4));
        mvc.perform(post("/v1/portfolio/{id}/suggestions", accountId).contentType("application/json")
                        .content("{\"amount\":600,\"currency\":\"BRL\"}"))
                .andExpect(status().is4xxClientError());
        mvc.perform(post("/v1/portfolio/{id}/rebalance/sales", accountId).contentType("application/json")
                        .content("{\"mode\":\"REALLOCATION\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.sales[0].ticker").value("AAPL"))
                .andExpect(jsonPath("$.sales[0].quantity").value(2))
                .andExpect(jsonPath("$.reinvestedAmount").value(300));
        mvc.perform(put("/v1/portfolio/{id}/market-account/settings", accountId).contentType("application/json")
                        .content("{\"assets\":[{\"symbol\":\"AAPL\",\"targetPercentage\":70,\"contributionEnabled\":true},"
                                + "{\"symbol\":\"MSFT\",\"targetPercentage\":40,\"contributionEnabled\":true}]}"))
                .andExpect(status().isUnprocessableEntity());
        mvc.perform(get("/v1/portfolio/{id}/market-account/settings", accountId))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].targetPercentage").value(50));
        mvc.perform(put("/v1/portfolio/{id}/market-account/settings", accountId).contentType("application/json")
                        .content("{\"assets\":[{\"symbol\":\"MSFT\",\"targetPercentage\":50,\"contributionEnabled\":true}]}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].targetPercentage").value(50));
        mvc.perform(post("/v1/portfolio/{id}/suggestions", accountId).contentType("application/json")
                        .content("{\"amount\":600,\"currency\":\"USD\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.excludedAssets[*].tickerSymbol", hasItem("MSFT")));
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class ProviderConfig {
        @Bean
        MarketDataProvider testForeignProvider() {
            return new MarketDataProvider() {
                public String marketCode() { return "US"; }
                public String normalizeSymbol(String symbol) { return symbol.trim().toUpperCase(java.util.Locale.ROOT); }
                public Map<String, MarketQuote> getQuotes(List<String> symbols) {
                    Instant now = Instant.now();
                    return symbols.stream().collect(java.util.stream.Collectors.toMap(symbol -> symbol,
                            symbol -> new MarketQuote(symbol, "Apple", new BigDecimal("150"), "USD", null, now, now, "test")));
                }
                public MarketSearchPage search(String query, int page, int pageSize) {
                    return new MarketSearchPage(List.of(new MarketTicker("AAPL", "AAPL", "Apple", "stock",
                            "common", null, null, null, "EQUITIES", null)), false, List.of());
                }
            };
        }
    }
}
