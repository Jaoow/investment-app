package dev.jaoow.investmentapp.infrastructure.client;

import dev.jaoow.investmentapp.application.exception.MarketDataUnavailableException;
import dev.jaoow.investmentapp.application.service.MarketDataProviders;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.web.client.RestTemplate;

import java.time.Clock;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CotaTrackStocksConfigurationTests {
    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withUserConfiguration(TestConfiguration.class);

    @Test
    void leavesStocksDisabledByDefault() {
        contextRunner.run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).doesNotHaveBean(CotaTrackStocksProvider.class);
            assertThrows(MarketDataUnavailableException.class,
                    () -> context.getBean(MarketDataProviders.class).forMarket("US"));
        });
    }

    @Test
    void registersStocksOnlyWhenExplicitlyEnabledAndConfigured() {
        contextRunner.withPropertyValues(
                "investize.market-data.cotatrack-stocks.enabled=true",
                "investize.market-data.cotatrack-stocks.base-url=http://localhost:9090")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(CotaTrackStocksProvider.class);
                    assertThat(context.getBean(MarketDataProviders.class).forMarket("US"))
                            .isSameAs(context.getBean(CotaTrackStocksProvider.class));
                });
    }

    @Test
    void enablingWithoutBaseUrlFailsAtStartup() {
        contextRunner.withPropertyValues("investize.market-data.cotatrack-stocks.enabled=true")
                .run(context -> assertThat(context).hasFailed());
    }

    @Configuration(proxyBeanMethods = false)
    @Import({CotaTrackStocksProvider.class, MarketDataProviders.class})
    static class TestConfiguration {
        @Bean
        RestTemplate restTemplate() {
            return new RestTemplate();
        }

        @Bean
        Clock clock() {
            return Clock.systemUTC();
        }
    }
}
