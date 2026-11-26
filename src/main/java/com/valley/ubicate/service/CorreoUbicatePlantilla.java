package com.valley.ubicate.service;

import java.util.Map;

import org.springframework.web.util.HtmlUtils;

/**
 * Plantilla institucional unica para todos los correos de Ubícate Univalle.
 * Mantiene el diseno del correo de confirmacion de reserva y permite variar
 * titulo, saludo, introduccion, datos, nota y boton segun el tipo de aviso.
 */
public final class CorreoUbicatePlantilla {

    public static final String LOGO_RECURSO = "logo_rojo_ubicate.png";
    public static final String LOGO_CONTENT_ID = "logoUbicateReserva";

    private final String titulo;
    private final String saludo;
    private final String introduccion;
    private final String textoDetalle;
    private final String tituloDetalle;
    private final String etiqueta;
    private final Map<String, String> detalle;
    private final String notaTitulo;
    private final String nota;
    private final String botonTexto;
    private final String botonUrl;
    private final String htmlExtra;

    private CorreoUbicatePlantilla(Builder builder) {
        this.titulo = builder.titulo;
        this.saludo = builder.saludo;
        this.introduccion = builder.introduccion;
        this.textoDetalle = builder.textoDetalle;
        this.tituloDetalle = builder.tituloDetalle;
        this.etiqueta = builder.etiqueta;
        this.detalle = builder.detalle;
        this.notaTitulo = builder.notaTitulo;
        this.nota = builder.nota;
        this.botonTexto = builder.botonTexto;
        this.botonUrl = builder.botonUrl;
        this.htmlExtra = builder.htmlExtra;
    }

    public static Builder builder(String titulo) {
        return new Builder(titulo);
    }

    public static CorreoMensaje mensaje(String destinatario, String asunto, String texto, String html) {
        return new CorreoMensaje(destinatario, asunto, texto, html, true, LOGO_RECURSO, LOGO_CONTENT_ID);
    }

    //@HU-25 - mismo correo con copia para el solicitante.
    public static CorreoMensaje mensajeConCopia(String destinatario, String copia, String asunto,
            String texto, String html) {
        return new CorreoMensaje(destinatario, copia, asunto, texto, html, true,
                LOGO_RECURSO, LOGO_CONTENT_ID);
    }

    public static String enlaceAlternativo(String enlace) {
        String enlaceSeguro = esc(enlace);
        return """
                <tr>
                  <td style="padding:14px 32px 0 32px;">
                    <p style="margin:0 0 6px 0;font-size:13px;line-height:20px;color:#4B5563;">Si el botón no funciona, copia y pega el siguiente enlace en tu navegador:</p>
                    <p style="margin:0;font-size:13px;line-height:20px;word-break:break-all;"><a href="__ENLACE__" style="color:#B91C1C;text-decoration:underline;">__ENLACE__</a></p>
                  </td>
                </tr>
                """.replace("__ENLACE__", enlaceSeguro);
    }

    public String render() {
        String tituloSeguro = esc(titulo);
        String introduccionSegura = esc(introduccion);
        String seccionDetalle = seccionDetalle();
        String seccionNota = seccionNota();
        String seccionBoton = seccionBoton();

        return """
                <!DOCTYPE html>
                <html lang="es">
                <head>
                  <meta charset="UTF-8">
                  <meta name="viewport" content="width=device-width, initial-scale=1.0">
                  <title>Ubícate Univalle</title>
                </head>
                <body style="margin:0;padding:0;background:#F3F4F6;font-family:Arial,Helvetica,sans-serif;color:#1F2937;">
                  <div style="display:none;max-height:0;overflow:hidden;opacity:0;color:transparent;">
                    __TITULO__ · Ubícate Univalle
                  </div>
                  <table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0" style="background:#F3F4F6;">
                    <tr>
                      <td align="center" style="padding:24px 12px;">
                        <table role="presentation" width="640" cellpadding="0" cellspacing="0" border="0"
                               style="width:100%;max-width:640px;background:#FFFFFF;border-collapse:separate;border-radius:14px;overflow:hidden;">
                          <tr>
                            <td style="height:6px;background:#B91C1C;line-height:6px;font-size:0;">&nbsp;</td>
                          </tr>
                          <tr>
                            <td style="padding:26px 32px 20px 32px;background:#FFFFFF;">
                              <table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0">
                                <tr>
                                  <td width="124" valign="middle" style="width:124px;padding:0 18px 0 0;">
                                    <img src="cid:logoUbicateReserva" alt="Ubícate" width="116" height="100"
                                         style="display:block;width:116px;height:100px;border:0;outline:none;text-decoration:none;">
                                  </td>
                                  <td valign="middle" style="font-family:Arial,Helvetica,sans-serif;">
                                    <p style="margin:0 0 4px 0;font-size:20px;line-height:26px;font-weight:bold;color:#B91C1C;">Ubícate Univalle</p>
                                    <p style="margin:0;font-size:12px;line-height:18px;color:#6B7280;">Universidad del Valle - Seccional Palmira</p>
                                  </td>
                                </tr>
                              </table>
                            </td>
                          </tr>
                          <tr>
                            <td style="padding:0 32px;">
                              <div style="height:1px;background:#E5E7EB;line-height:1px;font-size:0;">&nbsp;</div>
                            </td>
                          </tr>
                          <tr>
                            <td style="padding:24px 32px 0 32px;">
                              <table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0"
                                     style="background:#FEF2F2;border:1px solid #FECACA;border-radius:12px;">
                                <tr>
                                  <td style="padding:20px 22px;">
                                    <p style="margin:0 0 6px 0;font-size:22px;line-height:29px;font-weight:bold;color:#B91C1C;">__TITULO__</p>
                                    <p style="margin:0;font-size:14px;line-height:22px;color:#4B5563;">__INTRODUCCION__</p>
                                  </td>
                                </tr>
                              </table>
                            </td>
                          </tr>
                __SECCION_DETALLE__
                __SECCION_NOTA__
                __SECCION_BOTON__
                __HTML_EXTRA__
                          <tr>
                            <td style="padding:28px 32px 30px 32px;">
                              <p style="margin:0;font-size:14px;line-height:22px;color:#4B5563;">Cordialmente,</p>
                              <p style="margin:6px 0 0 0;font-size:15px;line-height:22px;font-weight:bold;color:#111827;">Equipo Ubícate Univalle</p>
                              <div style="height:4px;width:44px;background:#B91C1C;margin-top:14px;line-height:4px;font-size:0;">&nbsp;</div>
                            </td>
                          </tr>
                          <tr>
                            <td style="padding:22px 32px 26px 32px;background:#F8FAFC;border-top:1px solid #E5E7EB;">
                              <p style="margin:0 0 4px 0;font-size:12px;line-height:18px;font-weight:bold;color:#374151;">Universidad del Valle - Seccional Palmira</p>
                              <p style="margin:0;font-size:11px;line-height:18px;color:#6B7280;">Carrera 31A N° 60-135, Barrio Zamorano</p>
                              <p style="margin:0;font-size:11px;line-height:18px;color:#6B7280;">Palmira, Valle del Cauca, Colombia</p>
                              <p style="margin:0;font-size:11px;line-height:18px;color:#6B7280;">PBX: +57 602 3212100 · webmaster.palmira@correounivalle.edu.co</p>
                              <p style="margin:8px 0 0 0;font-size:11px;line-height:18px;">
                                <a href="https://palmira.univalle.edu.co/" style="color:#B91C1C;text-decoration:none;font-weight:bold;">palmira.univalle.edu.co</a>
                              </p>
                            </td>
                          </tr>
                        </table>
                      </td>
                    </tr>
                  </table>
                </body>
                </html>
                """
                .replace("__TITULO__", tituloSeguro)
                .replace("__INTRODUCCION__", introduccionSegura)
                .replace("__SECCION_DETALLE__", seccionDetalle)
                .replace("__SECCION_NOTA__", seccionNota)
                .replace("__SECCION_BOTON__", seccionBoton)
                .replace("__HTML_EXTRA__", htmlExtra == null ? "" : htmlExtra);
    }

    private String seccionDetalle() {
        String saludoHtml = saludo.isBlank() ? ""
                : "<p style=\"margin:0 0 8px 0;font-size:16px;line-height:24px;font-weight:bold;color:#1F2937;\">"
                        + esc(saludo) + "</p>";
        String textoDetalleHtml = textoDetalle.isBlank() ? ""
                : "<p style=\"margin:0;font-size:14px;line-height:22px;color:#4B5563;\">"
                        + textoDetalle + "</p>";
        String filas = filas(detalle);
        if (saludoHtml.isEmpty() && textoDetalleHtml.isEmpty() && filas.isEmpty()) {
            return "";
        }

        StringBuilder seccion = new StringBuilder();
        if (!saludoHtml.isEmpty() || !textoDetalleHtml.isEmpty()) {
            seccion.append("""
                    <tr>
                      <td style="padding:24px 32px 0 32px;">
                        __SALUDO_HTML__
                        __TEXTO_DETALLE_HTML__
                      </td>
                    </tr>
                    """.replace("__SALUDO_HTML__", saludoHtml)
                    .replace("__TEXTO_DETALLE_HTML__", textoDetalleHtml));
        }
        if (!filas.isEmpty()) {
            String etiquetaHtml = etiqueta == null || etiqueta.isBlank() ? ""
                    : "<span style=\"display:inline-block;padding:5px 12px;background:#FEE2E2;border-radius:999px;font-size:11px;line-height:16px;font-weight:bold;color:#991B1B;text-transform:uppercase;\">"
                            + etiqueta + "</span>";
            seccion.append("""
                    <tr>
                      <td style="padding:20px 32px 0 32px;">
                        <table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0"
                               style="background:#FFFFFF;border:1px solid #E5E7EB;border-radius:12px;">
                          <tr>
                            <td style="padding:18px 20px 4px 20px;">
                              <table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0">
                                <tr>
                                  <td valign="middle" style="font-size:16px;line-height:22px;font-weight:bold;color:#111827;">__DETALLE_TITULO__</td>
                                  <td align="right" valign="middle">__DETALLE_ETIQUETA__</td>
                                </tr>
                              </table>
                            </td>
                          </tr>
                          <tr>
                            <td style="padding:8px 20px 16px 20px;">
                              <table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0">
                                __DETALLE_FILAS__
                              </table>
                            </td>
                          </tr>
                        </table>
                      </td>
                    </tr>
                    """.replace("__DETALLE_TITULO__", tituloDetalle)
                    .replace("__DETALLE_ETIQUETA__", etiquetaHtml)
                    .replace("__DETALLE_FILAS__", filas));
        }
        return seccion.toString();
    }

    private String seccionNota() {
        if ((notaTitulo == null || notaTitulo.isBlank()) && (nota == null || nota.isBlank())) {
            return "";
        }
        String tituloHtml = notaTitulo == null || notaTitulo.isBlank() ? ""
                : "<p style=\"margin:0 0 4px 0;font-size:13px;line-height:20px;font-weight:bold;color:#111827;\">"
                        + notaTitulo + "</p>";
        String notaHtml = nota == null || nota.isBlank() ? ""
                : "<p style=\"margin:0;font-size:13px;line-height:21px;color:#4B5563;\">"
                        + esc(nota) + "</p>";
        return """
                <tr>
                  <td style="padding:20px 32px 0 32px;">
                    <table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0"
                           style="background:#F9FAFB;border-left:4px solid #B91C1C;border-radius:0 8px 8px 0;">
                      <tr>
                        <td style="padding:16px 18px;">
                          __NOTA_TITULO_HTML__
                          __NOTA_TEXTO_HTML__
                        </td>
                      </tr>
                    </table>
                  </td>
                </tr>
                """.replace("__NOTA_TITULO_HTML__", tituloHtml)
                .replace("__NOTA_TEXTO_HTML__", notaHtml);
    }

    private String seccionBoton() {
        if (botonUrl == null || botonUrl.isBlank()) {
            return "";
        }
        String texto = botonTexto == null || botonTexto.isBlank() ? "Ingresar a Ubícate" : botonTexto;
        return """
                <tr>
                  <td align="center" style="padding:26px 32px 0 32px;">
                    <table role="presentation" cellpadding="0" cellspacing="0" border="0" align="center">
                      <tr>
                        <td align="center" style="background:#B91C1C;border-radius:8px;">
                          <a href="__BOTON_URL__" style="display:inline-block;padding:13px 30px;font-family:Arial,Helvetica,sans-serif;font-size:14px;line-height:20px;font-weight:bold;color:#FFFFFF;text-decoration:none;border-radius:8px;">__BOTON_TEXTO__</a>
                        </td>
                      </tr>
                    </table>
                  </td>
                </tr>
                """.replace("__BOTON_URL__", esc(botonUrl))
                .replace("__BOTON_TEXTO__", texto);
    }

    private static String filas(Map<String, String> detalle) {
        if (detalle == null || detalle.isEmpty()) {
            return "";
        }
        StringBuilder filas = new StringBuilder();
        detalle.forEach((etiqueta, valor) -> {
            filas.append("""
                    <tr>
                      <td valign="top" style="width:34%;padding:11px 14px 11px 0;border-bottom:1px solid #F1F5F9;font-size:13px;line-height:20px;font-weight:bold;color:#374151;">__FILA_ETIQUETA__</td>
                      <td valign="top" style="padding:11px 0;border-bottom:1px solid #F1F5F9;font-size:13px;line-height:20px;color:#111827;">__FILA_VALOR__</td>
                    </tr>
                    """.replace("__FILA_ETIQUETA__", esc(etiqueta))
                    .replace("__FILA_VALOR__", esc(valor == null ? "No registrado" : valor)));
        });
        return filas.toString();
    }

    private static String esc(String valor) {
        return HtmlUtils.htmlEscape(valor == null ? "" : valor);
    }

    public static final class Builder {

        private final String titulo;
        private String saludo = "";
        private String introduccion = "";
        private String textoDetalle = "";
        private String tituloDetalle = "Información";
        private String etiqueta;
        private Map<String, String> detalle = Map.of();
        private String notaTitulo;
        private String nota;
        private String botonTexto;
        private String botonUrl;
        private String htmlExtra;

        private Builder(String titulo) {
            this.titulo = titulo;
        }

        public Builder saludo(String saludo) {
            this.saludo = saludo == null ? "" : saludo;
            return this;
        }

        public Builder introduccion(String introduccion) {
            this.introduccion = introduccion == null ? "" : introduccion;
            return this;
        }

        public Builder detalle(String textoDetalle, String tituloDetalle, String etiqueta,
                Map<String, String> detalle) {
            this.textoDetalle = textoDetalle == null ? "" : textoDetalle;
            this.tituloDetalle = tituloDetalle == null || tituloDetalle.isBlank()
                    ? "Información" : tituloDetalle;
            this.etiqueta = etiqueta;
            this.detalle = detalle == null ? Map.of() : detalle;
            return this;
        }

        public Builder nota(String titulo, String nota) {
            this.notaTitulo = titulo;
            this.nota = nota;
            return this;
        }

        public Builder boton(String texto, String url) {
            this.botonTexto = texto;
            this.botonUrl = url;
            return this;
        }

        public Builder htmlExtra(String htmlExtra) {
            this.htmlExtra = htmlExtra;
            return this;
        }

        public String render() {
            return new CorreoUbicatePlantilla(this).render();
        }
    }
}
