package com.valley.ubicate.service;

public record CorreoMensaje(
        String destinatario,
        String asunto,
        String texto,
        String html,
        boolean incluirLogo,
        String logoRecurso,
        String logoContentId) {

    public static final String LOGO_PREDETERMINADO = "logo-ubicate.png";
    public static final String CONTENT_ID_PREDETERMINADO = "logoUbicate";

    public CorreoMensaje(String destinatario, String asunto, String texto, String html,
            boolean incluirLogo) {
        this(destinatario, asunto, texto, html, incluirLogo,
                LOGO_PREDETERMINADO, CONTENT_ID_PREDETERMINADO);
    }

    public CorreoMensaje {
        if (logoRecurso == null || logoRecurso.isBlank()) {
            logoRecurso = LOGO_PREDETERMINADO;
        }
        if (logoContentId == null || logoContentId.isBlank()) {
            logoContentId = CONTENT_ID_PREDETERMINADO;
        }
    }
}
