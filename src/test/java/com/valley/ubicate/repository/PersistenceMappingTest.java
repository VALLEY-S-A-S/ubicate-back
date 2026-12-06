package com.valley.ubicate.repository;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.Entity;
import org.hibernate.boot.MetadataSources;
import org.hibernate.boot.registry.StandardServiceRegistryBuilder;
import org.hibernate.dialect.PostgreSQLDialect;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;

class PersistenceMappingTest {
    @Test
    void mapeoCompletoYConsultasDeRepositorios_seValidanSinServidor() throws Exception {
        var registry = new StandardServiceRegistryBuilder()
                .applySetting("hibernate.dialect", PostgreSQLDialect.class.getName())
                .applySetting("hibernate.boot.allow_jdbc_metadata_access", false)
                .applySetting("hibernate.hbm2ddl.auto", "none")
                .build();
        try {
            var scanner = new ClassPathScanningCandidateComponentProvider(false);
            scanner.addIncludeFilter(new AnnotationTypeFilter(Entity.class));
            var sources = new MetadataSources(registry);
            for (var candidate : scanner.findCandidateComponents("com.valley.ubicate.model")) {
                sources.addAnnotatedClass(Class.forName(candidate.getBeanClassName()));
            }
            try (var factory = sources.buildMetadata().buildSessionFactory();
                 var entityManager = factory.createEntityManager()) {
                var repositories = new JpaRepositoryFactory(entityManager);
                assertThat(repositories.getRepository(UsuarioRepository.class)).isNotNull();
                assertThat(repositories.getRepository(ConfiguracionInicialRepository.class)).isNotNull();
                assertThat(repositories.getRepository(TokenVerificacionRepository.class)).isNotNull();
                assertThat(repositories.getRepository(EnvioCorreoRepository.class)).isNotNull();
                assertThat(repositories.getRepository(ImportacionUsuarioFilaRepository.class)).isNotNull();
                assertThat(repositories.getRepository(ImportacionUsuarioRepository.class)).isNotNull();
                assertThat(repositories.getRepository(ReporteRepository.class)).isNotNull();
                assertThat(repositories.getRepository(EvidenciaReporteRepository.class)).isNotNull();
                assertThat(repositories.getRepository(CambioPuntualAulaRepository.class)).isNotNull();
                assertThat(repositories.getRepository(FranjaAcademicaRepository.class)).isNotNull();
                // HU-25: valida el JPQL de disponibilidad, doble bloqueo y
                // candado pesimista sin necesitar un servidor de base de datos.
                assertThat(repositories.getRepository(AsignacionEspacioRepository.class)).isNotNull();
                assertThat(repositories.getRepository(ReservaRepository.class)).isNotNull();
                assertThat(repositories.getRepository(EspacioRepository.class)).isNotNull();
            }
        } finally {
            StandardServiceRegistryBuilder.destroy(registry);
        }
    }
}
