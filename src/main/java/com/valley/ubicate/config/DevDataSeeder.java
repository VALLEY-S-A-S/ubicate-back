package com.valley.ubicate.config;

import java.nio.charset.StandardCharsets;

import javax.sql.DataSource;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

//@lady vidal
//carga los datos de ejemplo del horario solo cuando la aplicacion arranca con
//el perfil "dev". No usa Flyway, por lo que estos datos de prueba nunca se
//aplican en produccion. El script es idempotente, asi que reiniciar en dev no
//duplica registros.
@Configuration(proxyBeanMethods = false)
@Profile("dev")
public class DevDataSeeder {

    private static final Logger log = LoggerFactory.getLogger(DevDataSeeder.class);
    private static final String SCRIPT = "db/dev-data/seed_horario_academico.sql";

    @Bean
    ApplicationRunner seedDatosDeEjemplo(DataSource dataSource) {
        return args -> {
            ResourceDatabasePopulator populator = new ResourceDatabasePopulator();
            populator.setSqlScriptEncoding(StandardCharsets.UTF_8.name());
            populator.addScript(new ClassPathResource(SCRIPT));
            populator.execute(dataSource);
            log.info("Datos de ejemplo de desarrollo aplicados desde {}", SCRIPT);
        };
    }
}
