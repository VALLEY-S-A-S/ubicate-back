package com.valley.ubicate.config;

import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.flyway.FlywayMigrationStrategy;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

@TestConfiguration(proxyBeanMethods = false)
public class TestDatabaseResetConfig {
    private static final Pattern TEST_DATABASE = Pattern.compile(
            "^(?:jdbc:postgresql://[^/]+/ubicate_b\\d+"
                    + "|jdbc:tc:postgresql(?::[^:/?]+)?:///ubicate_b\\d+)(?:\\?.*)?$");

    @Bean
    @ConditionalOnProperty(name = "test.db.reset", havingValue = "true")
    FlywayMigrationStrategy cleanMigrateStrategy(@Value("${spring.datasource.url}") String datasourceUrl) {
        return flyway -> {
            if (!TEST_DATABASE.matcher(datasourceUrl).matches()) {
                throw new IllegalStateException(
                        "test.db.reset solo permite bases ubicate_bN: " + datasourceUrl);
            }
            flyway.clean();
            flyway.migrate();
        };
    }
}
