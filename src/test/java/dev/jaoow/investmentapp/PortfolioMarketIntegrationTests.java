package dev.jaoow.investmentapp;

import dev.jaoow.investmentapp.domain.entity.Portfolio;
import dev.jaoow.investmentapp.domain.entity.user.User;
import dev.jaoow.investmentapp.domain.repository.PortfolioRepository;
import dev.jaoow.investmentapp.domain.repository.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class PortfolioMarketIntegrationTests {
    @Autowired private MockMvc mvc;
    @Autowired private UserRepository users;
    @Autowired private PortfolioRepository portfolios;
    private Long rootId;
    private Long childId;

    @BeforeEach
    void setUp() {
        User user = new User();
        user.setName("Market owner");
        user.setEmail("markets-owner@example.test");
        user.setPassword("unused");
        user = users.save(user);
        Portfolio root = new Portfolio();
        root.setUser(user);
        root.setName("Legacy portfolio");
        root = portfolios.saveAndFlush(root);
        rootId = root.getId();
        Portfolio child = new Portfolio();
        child.setUser(user);
        child.setName("Foreign market");
        child.setMarketCode("US");
        child.setParentPortfolioId(rootId);
        childId = portfolios.saveAndFlush(child).getId();
    }

    @Test
    @WithMockUser(username = "markets-owner@example.test", roles = "USER")
    void listsOwnedContextsFromRootOrChildAndPreservesLegacyPortfolioId() throws Exception {
        mvc.perform(get("/v1/portfolio"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(rootId));
        for (Long id : new Long[]{rootId, childId}) {
            mvc.perform(get("/v1/portfolio/{id}/markets", id))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$", hasSize(2)))
                    .andExpect(jsonPath("$[0].portfolioId").value(rootId))
                    .andExpect(jsonPath("$[0].rootPortfolioId").value(rootId))
                    .andExpect(jsonPath("$[0].marketCode").value("BR"))
                    .andExpect(jsonPath("$[0].currencyCode").value("BRL"))
                    .andExpect(jsonPath("$[1].portfolioId").value(childId))
                    .andExpect(jsonPath("$[1].rootPortfolioId").value(rootId))
                    .andExpect(jsonPath("$[1].marketCode").value("US"))
                    .andExpect(jsonPath("$[1].currencyCode").value("USD"));
        }
        mvc.perform(delete("/v1/portfolio/{id}", rootId))
                .andExpect(status().isNoContent());
    }

    @Test
    @WithMockUser(username = "other@example.test", roles = "USER")
    void deniesOtherUsersAccessToMarketContexts() throws Exception {
        mvc.perform(get("/v1/portfolio/{id}/markets", rootId)).andExpect(status().isForbidden());
        mvc.perform(get("/v1/portfolio/{id}/markets", childId)).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "markets-owner@example.test", roles = "USER")
    void neverUsesBrazilianSummaryForForeignMarketEvenWithoutQuotes() throws Exception {
        mvc.perform(get("/v1/portfolio/{id}/overview", childId).param("includeQuotes", "false"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("MARKET_DATA_UNAVAILABLE"));
    }
}
