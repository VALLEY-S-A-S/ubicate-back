package com.valley.ubicate.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.web.client.RestClient;

@Configuration
public class CorreoConfig {

    @Bean
    public CorreoTransport correoTransport(JavaMailSender smtp,
            @Value("${app.mail.from:noreply@ubicate.com}") String from,
            @Value("${app.mail.from-name:Ubícate Univalle}") String fromName,
            @Value("${app.mail.mailtrap.token:}") String mailtrapToken,
            @Value("${app.mail.mailtrap.url:https://send.api.mailtrap.io/api/send}") String mailtrapUrl,
            @Value("${app.mail.send-delay-ms:0}") long sendDelayMs) {
        if (mailtrapToken != null && !mailtrapToken.isBlank()) {
            return new MailtrapApiCorreoTransport(
                    mailtrapToken.trim(),
                    mailtrapUrl,
                    from,
                    fromName,
                    RestClient.builder().build());
        }
        return new SmtpCorreoTransport(smtp, from, fromName, sendDelayMs);
    }
}
