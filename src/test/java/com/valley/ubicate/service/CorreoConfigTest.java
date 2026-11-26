package com.valley.ubicate.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import org.junit.jupiter.api.Test;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mock.env.MockEnvironment;

class CorreoConfigTest {

    private static final String SANDBOX_HOST = "sandbox.smtp.mailtrap.io";
    private static final String API_URL = "https://send.api.mailtrap.io/api/send";

    private final CorreoConfig config = new CorreoConfig();
    private final JavaMailSender smtp = mock(JavaMailSender.class);

    @Test
    void testProfileAlwaysUsesInMemoryEvenIfThereIsApiToken() {
        var transport = crear("test", "smtp.invalid", "token-de-prueba");

        assertThat(transport).isInstanceOf(InMemoryCorreoTransport.class);
    }

    @Test
    void nonProductionIgnoresApiTokenAndUsesMailtrapSandboxSmtp() {
        var transport = crear("dev", SANDBOX_HOST, "token-que-no-debe-usarse-en-dev");

        assertThat(transport).isInstanceOf(SmtpCorreoTransport.class);
    }

    @Test
    void nonProductionRejectsAHostOutsideTheSandboxEvenWithApiToken() {
        assertThatThrownBy(() -> crear("dev", "smtp.example.com", "token-de-prueba"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(SANDBOX_HOST);
    }

    @Test
    void productionUsesMailtrapApiWhenItsTokenIsConfigured() {
        var transport = crear("prod", "smtp.example.com", "token-produccion");

        assertThat(transport).isInstanceOf(MailtrapApiCorreoTransport.class);
    }

    @Test
    void productionWithoutApiTokenUsesConfiguredSmtp() {
        var transport = crear("prod", "smtp.example.com", "");

        assertThat(transport).isInstanceOf(SmtpCorreoTransport.class);
    }

    @Test
    void productionWithoutTokenCannotFallBackToSandbox() {
        assertThatThrownBy(() -> crear("prod", SANDBOX_HOST, ""))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("perfil prod requiere");
    }

    private CorreoTransport crear(String perfil, String host, String token) {
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles(perfil);
        return config.correoTransport(
                smtp,
                "noreply@example.com",
                "Ubícate Test",
                token,
                API_URL,
                0,
                host,
                environment);
    }
}
