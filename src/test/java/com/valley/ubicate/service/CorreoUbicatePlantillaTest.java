package com.valley.ubicate.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

class CorreoUbicatePlantillaTest {

    @Test
    void documentoIncluyeSeccionesYEscapaDatosDinamicos() {
        Map<String, String> detalle = new LinkedHashMap<>();
        detalle.put("Espacio", "<b>Aula 102</b>");
        detalle.put("Solicitante", "Ana & Luis");

        String html = CorreoUbicatePlantilla.builder("Nuevo reporte registrado")
                .saludo("Hola <script>alert(1)</script>,")
                .introduccion("Se registró un reporte en Aula & Laboratorio.")
                .detalle("Estos son los datos:", "Información del reporte", "Nuevo reporte", detalle)
                .nota("¿Qué sigue?", "Para atender este reporte, revisa el aplicativo Ubícate en tu teléfono móvil.")
                .boton("Continuar", "http://localhost:5173/?a=1&b=2")
                .htmlExtra(CorreoUbicatePlantilla.enlaceAlternativo("http://localhost:8080/verify?token=a&b=2"))
                .render();

        assertThat(html)
                .contains("Nuevo reporte registrado")
                .contains("Información del reporte")
                .contains("Nuevo reporte")
                .contains("&lt;b&gt;Aula 102&lt;/b&gt;")
                .contains("Ana &amp; Luis")
                .contains("&lt;script&gt;")
                .doesNotContain("<script>")
                .contains("cid:logoUbicateReserva")
                .contains("href=\"http://localhost:5173/?a=1&amp;b=2\"")
                .contains("Si el botón no funciona")
                .contains("http://localhost:8080/verify?token=a&amp;b=2")
                .contains("Ubícate")
                .doesNotContain("Ubícate Univalle")
                .doesNotContain("Universidad del Valle")
                .doesNotContain("Carrera 31A")
                .doesNotContain("palmira.univalle.edu.co");
    }

    @Test
    void documentoOmiteSeccionesOpcionales() {
        String html = CorreoUbicatePlantilla.builder("Verifica tu cuenta")
                .introduccion("Confirma tu correo.")
                .render();

        assertThat(html)
                .contains("Verifica tu cuenta")
                .contains("Confirma tu correo.")
                .doesNotContain("¿Qué sigue?")
                .doesNotContain("Información de la reserva")
                .doesNotContain("padding:13px 30px");
    }

    @Test
    void mensajeUsaLogoRojoInstitucional() {
        CorreoMensaje mensaje = CorreoUbicatePlantilla.mensaje(
                "destino@correounivalle.edu.co", "Asunto", "Texto", "<p>Html</p>");

        assertThat(mensaje.incluirLogo()).isTrue();
        assertThat(mensaje.logoRecurso()).isEqualTo(CorreoUbicatePlantilla.LOGO_RECURSO);
        assertThat(mensaje.logoContentId()).isEqualTo(CorreoUbicatePlantilla.LOGO_CONTENT_ID);
    }
}
