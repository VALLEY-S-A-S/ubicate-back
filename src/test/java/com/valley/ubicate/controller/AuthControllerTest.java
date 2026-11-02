package com.valley.ubicate.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import com.valley.ubicate.service.AuthService;

@ExtendWith(MockitoExtension.class)
class AuthControllerTest {

    @Mock AuthService authService;
    @InjectMocks AuthController controller;

    @Test
    void verificarCuenta_devuelveHtmlDeExitoConPorcentajeCssLiteral() {
        when(authService.verify("token-valido")).thenReturn("OK");

        ResponseEntity<String> response = controller.verify("token-valido");

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getHeaders().getContentType())
                .isEqualTo(MediaType.parseMediaType("text/html;charset=UTF-8"));
        assertThat(response.getBody())
                .contains("¡Cuenta verificada!", "Tu cuenta ha sido activada correctamente.", "width: 90%;")
                .doesNotContain("90%%", "%s", "Enlace inválido o expirado");
        verify(authService).verify("token-valido");
    }

    @ParameterizedTest
    @ValueSource(strings = {"INVALID", "EXPIRED", "USED"})
    void enlaceNoUtilizable_devuelveHtmlConExplicacion(String result) {
        when(authService.verify("token-no-utilizable")).thenReturn(result);

        ResponseEntity<String> response = controller.verify("token-no-utilizable");

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getHeaders().getContentType())
                .isEqualTo(MediaType.parseMediaType("text/html;charset=UTF-8"));
        assertThat(response.getBody())
                .contains("Enlace inválido o expirado", "ha expirado o ya fue utilizado", "width: 90%;")
                .doesNotContain("90%%", "%s", "¡Cuenta verificada!");
        verify(authService).verify("token-no-utilizable");
    }
}
