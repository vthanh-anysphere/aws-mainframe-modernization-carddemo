package com.example.carddemo.poc.typelist.adapter;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.carddemo.poc.typelist.adapter.web.TypeListController;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.context.ConfigurationPropertiesAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class TypeListContextTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(ConfigurationPropertiesAutoConfiguration.class))
            .withUserConfiguration(TypeListConfiguration.class, TypeListController.class);

    @Test
    @DisplayName("BR-COTRTLIC-043 the list transaction is wired only when its database URL is configured")
    void conditionalOnDatabase() {
        runner.run(context -> assertThat(context).doesNotHaveBean(TypeListController.class));
        runner.withPropertyValues(TypeListConfiguration.JDBC_URL + "=jdbc:postgresql://localhost:5432/carddemo")
                .run(context -> assertThat(context).hasSingleBean(TypeListController.class));
    }
}
