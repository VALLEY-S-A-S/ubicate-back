package com.valley.ubicate.service;

public record CorreoMensaje(
        String destinatario,
        String asunto,
        String texto,
        String html,
        boolean incluirLogo) {
}
