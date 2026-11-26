package com.valley.ubicate.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.web.client.RestClient;

@Slf4j
@Configuration
public class CorreoConfig {

    static final String PERFIL_TEST = "test";
    static final String PERFIL_PROD = "prod";
    static final String HOST_MAILTRAP_SANDBOX = "sandbox.smtp.mailtrap.io";

    @Bean
    public CorreoTransport correoTransport(JavaMailSender smtp,
            @Value("${app.mail.from:noreply@ubicate.com}") String from,
            @Value("${app.mail.from-name:Ubícate Univalle}") String fromName,
            @Value("${app.mail.mailtrap.token:}") String mailtrapToken,
            @Value("${app.mail.mailtrap.url:https://send.api.mailtrap.io/api/send}") String mailtrapUrl,
            @Value("${app.mail.send-delay-ms:0}") long sendDelayMs,
            @Value("${spring.mail.host:}") String host,
            Environment environment) {
        //@HU-25 - el perfil de pruebas nunca crea SmtpCorreoTransport: los
        //tests capturan los mensajes en memoria y no tocan la red.
        if (perfil(environment, PERFIL_TEST)) {
            log.info("Transporte de correo activo: InMemoryCorreoTransport (perfil test)");
            return new InMemoryCorreoTransport();
        }

        boolean produccion = perfil(environment, PERFIL_PROD);
        if (!produccion) {
            //@HU-25 - los perfiles no productivos nunca usan la API transaccional:
            //MAILTRAP es un token de envío real, no credencial del sandbox SMTP.
            if (!esMailtrap(host)) {
                throw new IllegalStateException("El perfil "
                        + java.util.Arrays.toString(environment.getActiveProfiles())
                        + " no es productivo: el correo debe salir por Mailtrap (" + HOST_MAILTRAP_SANDBOX
                        + ") o por el transporte simulado, no por '" + host + "'.");
            }
            CorreoTransport transporte = new SmtpCorreoTransport(smtp, from, fromName, sendDelayMs);
            log.info("Transporte de correo activo: {} (SMTP sandbox no productivo)",
                    transporte.getClass().getSimpleName());
            return transporte;
        }

        if (mailtrapToken != null && !mailtrapToken.isBlank()) {
            CorreoTransport porApi = new MailtrapApiCorreoTransport(mailtrapToken.trim(), mailtrapUrl,
                    from, fromName, RestClient.builder().build());
            log.info("Transporte de correo activo: {}", porApi.getClass().getSimpleName());
            return porApi;
        }

        if (host == null || host.isBlank() || esMailtrap(host)) {
            throw new IllegalStateException("El perfil prod requiere MAILTRAP para la API transaccional "
                    + "o un MAIL_HOST SMTP de producción distinto del sandbox.");
        }

        CorreoTransport transporte = new SmtpCorreoTransport(smtp, from, fromName, sendDelayMs);
        log.info("Transporte de correo activo: {}", transporte.getClass().getSimpleName());
        return transporte;
    }

    private static boolean perfil(Environment environment, String esperado) {
        for (String perfil : environment.getActiveProfiles()) {
            if (esperado.equalsIgnoreCase(perfil)) {
                return true;
            }
        }
        return false;
    }

    private static boolean esMailtrap(String host) {
        return host != null && HOST_MAILTRAP_SANDBOX.equalsIgnoreCase(host.trim());
    }
}
