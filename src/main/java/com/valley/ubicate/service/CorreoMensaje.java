package com.valley.ubicate.service;

public record CorreoMensaje(
        String destinatario,
        String copia,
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
        this(destinatario, null, asunto, texto, html, incluirLogo,
                LOGO_PREDETERMINADO, CONTENT_ID_PREDETERMINADO);
    }

    public CorreoMensaje(String destinatario, String asunto, String texto, String html,
            boolean incluirLogo, String logoRecurso, String logoContentId) {
        this(destinatario, null, asunto, texto, html, incluirLogo, logoRecurso, logoContentId);
    }

    //@HU-25 - correo con copia: el formulario de Sala de sistemas se envía al
    //responsable y se copia al solicitante para que tenga constancia.
    public static CorreoMensaje conCopia(String destinatario, String copia, String asunto,
            String texto, String html) {
        return new CorreoMensaje(destinatario, copia, asunto, texto, html, true,
                LOGO_PREDETERMINADO, CONTENT_ID_PREDETERMINADO);
    }

    public CorreoMensaje {
        if (logoRecurso == null || logoRecurso.isBlank()) {
            logoRecurso = LOGO_PREDETERMINADO;
        }
        if (logoContentId == null || logoContentId.isBlank()) {
            logoContentId = CONTENT_ID_PREDETERMINADO;
        }
        if (copia != null && copia.isBlank()) {
            copia = null;
        }
    }
}
