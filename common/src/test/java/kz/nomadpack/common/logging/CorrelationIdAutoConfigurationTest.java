package kz.nomadpack.common.logging;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

class CorrelationIdAutoConfigurationTest {

    private final WebApplicationContextRunner runner = new WebApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(CorrelationIdAutoConfiguration.class));

    @Test
    void registersCorrelationIdFilterByDefaultInServletWebApps() {
        runner.run(context -> {
            assertThat(context).hasSingleBean(CorrelationIdFilter.class);
        });
    }

    @Test
    void backsOffWhenCustomCorrelationIdFilterBeanIsPresent() {
        runner.withUserConfiguration(CustomFilterConfig.class).run(context -> {
            assertThat(context).hasSingleBean(CorrelationIdFilter.class);
            assertThat(context).getBean("customCorrelationIdFilter").isSameAs(context.getBean(CorrelationIdFilter.class));
        });
    }

    @Configuration(proxyBeanMethods = false)
    static class CustomFilterConfig {
        @Bean
        CorrelationIdFilter customCorrelationIdFilter() {
            return new CorrelationIdFilter();
        }
    }
}
