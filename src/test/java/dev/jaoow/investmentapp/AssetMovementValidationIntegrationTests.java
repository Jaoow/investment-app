package dev.jaoow.investmentapp;

import dev.jaoow.investmentapp.domain.entity.Portfolio;
import dev.jaoow.investmentapp.application.service.MarketTickerProvider;
import dev.jaoow.investmentapp.domain.entity.user.User;
import dev.jaoow.investmentapp.domain.repository.PortfolioRepository;
import dev.jaoow.investmentapp.domain.repository.AssetMovementRepository;
import dev.jaoow.investmentapp.domain.entity.AssetMovement;
import dev.jaoow.investmentapp.domain.model.MovementType;
import dev.jaoow.investmentapp.domain.repository.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@WithMockUser(username = "movement-owner@example.com", roles = "USER")
class AssetMovementValidationIntegrationTests {
    @Autowired private MockMvc mvc;
    @Autowired private UserRepository users;
    @Autowired private PortfolioRepository portfolios;
    @Autowired private AssetMovementRepository movements;
    @MockBean private MarketTickerProvider marketTickers;
    private Long portfolioId;

    @BeforeEach
    void setUp() {
        User user = new User();
        user.setName("Movement owner");
        user.setEmail("movement-owner@example.com");
        user.setPassword("not-used");
        user = users.save(user);
        Portfolio portfolio = new Portfolio();
        portfolio.setName("Movements");
        portfolio.setUser(user);
        portfolioId = portfolios.save(portfolio).getId();
    }

    @Test
    void rejectsMovementForTickerOutsideCatalog() throws Exception {
        movement("FAKE99", "BUY", "1").andExpect(status().isBadRequest());
    }

    @Test
    void normalizesTickerAndRejectsSaleAboveHeldQuantity() throws Exception {
        mvc.perform(post("/v1/ticker/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"symbol\":\"TEST4\",\"category\":\"EQUITIES\"}"))
                .andExpect(status().isOk());
        movement(" test4 ", "BUY", "10").andExpect(status().isCreated())
                .andExpect(jsonPath("$.tickerSymbol").value("TEST4"));
        movement("TEST4", "SELL", "11").andExpect(status().isUnprocessableEntity());
        movement("TEST4", "SELL", "10").andExpect(status().isCreated());
        movement("TEST4", "SELL", "1").andExpect(status().isUnprocessableEntity());
    }

    @Test
    void filtersAcrossHistoryAndSummarizesGrossValuesForTheOwnedPortfolio() throws Exception {
        Portfolio portfolio = portfolios.findById(portfolioId).orElseThrow();
        saveMovement(portfolio, "PETR4", MovementType.BUY, "2026-01-02", "2", "10");
        saveMovement(portfolio, "PETR4", MovementType.SELL, "2026-02-02", "1", "12");
        saveMovement(portfolio, "VALE3", MovementType.BUY, "2026-02-02", "3", "20");
        AssetMovement adjustment = new AssetMovement();
        adjustment.setPortfolio(portfolio);
        adjustment.setTickerSymbol("PETR4");
        adjustment.setType(MovementType.POSITION_ADJUSTMENT);
        adjustment.setDate(LocalDate.parse("2026-03-01"));
        adjustment.setAdjustmentQuantity(BigDecimal.ONE);
        adjustment.setAdjustmentTotalCost(BigDecimal.TEN);
        adjustment.setPreviousQuantity(BigDecimal.ONE);
        adjustment.setPreviousTotalCost(BigDecimal.TEN);
        adjustment.setReason("Correção");
        adjustment.setAdjustmentAuthor("movement-owner@example.com");
        adjustment.setAdjustmentRecordedAt(java.time.Instant.parse("2026-03-01T12:00:00Z"));
        adjustment.setAdjustmentRequestId(java.util.UUID.randomUUID());
        adjustment.setAdjustmentExpectedRevision(0L);
        adjustment.setAdjustmentResultRevision(1L);
        movements.saveAndFlush(adjustment);

        mvc.perform(get("/v1/portfolio/{id}/movement", portfolioId)
                        .param("search", "petr").param("from", "2026-02-01").param("to", "2026-02-28").param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].type").value("SELL"));
        mvc.perform(get("/v1/portfolio/{id}/movement/summary", portfolioId).param("search", "petr"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(3))
                .andExpect(jsonPath("$.purchases").value(20))
                .andExpect(jsonPath("$.sales").value(12));
        mvc.perform(get("/v1/portfolio/{id}/movement/summary", portfolioId).param("type", "POSITION_ADJUSTMENT"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(1))
                .andExpect(jsonPath("$.purchases").value(0));
        mvc.perform(get("/v1/portfolio/{id}/movement/summary", portfolioId).param("search", "%"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(0));
        mvc.perform(get("/v1/portfolio/{id}/movement/summary", -1))
                .andExpect(status().isNotFound());
    }

    private void saveMovement(Portfolio portfolio, String symbol, MovementType type, String date, String quantity, String price) {
        AssetMovement item = new AssetMovement();
        item.setPortfolio(portfolio);
        item.setTickerSymbol(symbol);
        item.setType(type);
        item.setDate(LocalDate.parse(date));
        item.setQuantity(new BigDecimal(quantity));
        item.setPrice(new BigDecimal(price));
        movements.saveAndFlush(item);
    }

    private ResultActions movement(String symbol, String type, String quantity) throws Exception {
        return mvc.perform(post("/v1/portfolio/{id}/movement", portfolioId).contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"tickerSymbol":"%s","quantity":%s,"price":10,"type":"%s","date":"2026-01-02"}
                        """.formatted(symbol, quantity, type)));
    }
}
