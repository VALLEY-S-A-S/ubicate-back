package com.valley.ubicate.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.Test;

class MigrationVersionTest {
    @Test void versionedMigrationsHaveUniqueFlywayVersions() throws Exception {
        var versions = new HashMap<MigrationVersion, List<String>>();
        try (var files = Files.list(Path.of("src/main/resources/db/migration"))) {
            for (var file : files.filter(Files::isRegularFile).toList()) {
                String name = file.getFileName().toString();
                int separator = name.indexOf("__");
                if (!name.startsWith("V") || !name.endsWith(".sql") || separator < 2) continue;
                var version = MigrationVersion.fromVersion(name.substring(1, separator));
                versions.computeIfAbsent(version, key -> new ArrayList<>()).add(name);
            }
        }
        assertThat(versions).isNotEmpty();
        versions.forEach((version, names) ->
                assertThat(names).as("Flyway version %s: %s", version, names).hasSize(1));
    }
}
