package com.valley.ubicate.service;

import java.util.List;
import java.util.Map;

import org.springframework.web.util.HtmlUtils;

public final class CorreoPlantilla {

    private static final String DIRECCION = "Carrera 31A N° 60-135, Barrio Zamorano";
    private static final String CIUDAD = "Palmira, Valle del Cauca, Colombia";
    private static final String PBX = "+57 602 3212100";
    private static final String CORREO = "webmaster.palmira@correounivalle.edu.co";
    private static final String SITIO = "https://palmira.univalle.edu.co/";

    private CorreoPlantilla() {
    }

    public static String documento(String subtitulo, String cuerpoHtml) {
        String subtituloSeguro = HtmlUtils.htmlEscape(subtitulo == null ? "" : subtitulo);
        return """
                <!DOCTYPE html>
                <html lang="es">
                <head>
                  <meta charset="UTF-8">
                  <meta name="viewport" content="width=device-width, initial-scale=1.0">
                  <title>Ubícate Univalle</title>
                </head>
                <body style="margin:0;padding:0;background:#ffffff;font-family:Tahoma,Arial,sans-serif;color:#333333;">
                  <table role="presentation" width="100%%" cellpadding="0" cellspacing="0" border="0" style="background:#ffffff;">
                    <tr>
                      <td align="center" style="padding:24px 12px;">
                        <table role="presentation" width="640" cellpadding="0" cellspacing="0" border="0" style="width:100%%;max-width:640px;background:#ffffff;">
                          <tr>
                            <td align="center" style="padding:0 0 18px 0;">
                              <table role="presentation" cellpadding="0" cellspacing="0" border="0" align="center">
                                <tr>
                                  <td style="padding:0 10px 0 0;vertical-align:middle;">
                                    <img src="cid:logoUbicate" alt="Ubícate" width="56" height="56" style="display:block;width:56px;height:56px;border:0;outline:none;">
                                  </td>
                                  <td style="vertical-align:middle;font-family:Tahoma,Arial,sans-serif;font-size:28px;line-height:32px;font-weight:bold;color:#A11C1F;">Ubícate</td>
                                </tr>
                              </table>
                            </td>
                          </tr>
                          <tr>
                            <td style="padding:0 0 22px 0;">
                              <div style="height:6px;background:#C62828;line-height:6px;font-size:0;">&nbsp;</div>
                            </td>
                          </tr>
                          <tr>
                            <td style="padding:0 8px;">
                              <h1 style="margin:0 0 6px 0;font-size:18px;line-height:24px;font-weight:bold;text-align:center;color:#111111;text-transform:uppercase;">Ubícate Univalle</h1>
                              <h2 style="margin:0 0 26px 0;font-size:14px;line-height:20px;font-weight:bold;text-align:center;color:#C62828;text-transform:uppercase;">%s</h2>
                              %s
                            </td>
                          </tr>
                          <tr>
                            <td style="padding:32px 8px 0 8px;">
                              <p style="margin:0;font-size:14px;line-height:22px;color:#333333;">Cordialmente,</p>
                              <p style="margin:8px 0 0 0;font-size:14px;line-height:22px;font-weight:bold;color:#111111;">Ubícate Univalle</p>
                              <p style="margin:0;font-size:14px;line-height:22px;color:#333333;">Universidad del Valle - Seccional Palmira</p>
                            </td>
                          </tr>
                          <tr>
                            <td style="padding:24px 0 0 0;">
                              <div style="height:6px;background:#C62828;line-height:6px;font-size:0;">&nbsp;</div>
                            </td>
                          </tr>
                          <tr>
                            <td align="center" style="padding:14px 8px 0 8px;font-size:10px;line-height:16px;color:#555555;">
                              <p style="margin:0;">Universidad del Valle - Seccional Palmira</p>
                              <p style="margin:0;">%s</p>
                              <p style="margin:0;">%s</p>
                              <p style="margin:0;">PBX: %s · %s</p>
                              <p style="margin:0;"><a href="%s" style="color:#C62828;text-decoration:none;">palmira.univalle.edu.co</a></p>
                            </td>
                          </tr>
                        </table>
                      </td>
                    </tr>
                  </table>
                </body>
                </html>
                """.formatted(subtituloSeguro, cuerpoHtml == null ? "" : cuerpoHtml,
                DIRECCION, CIUDAD, PBX, CORREO, SITIO);
    }

    public static String parrafo(String texto) {
        return "<p style=\"margin:0 0 14px 0;font-size:14px;line-height:22px;color:#333333;\">"
                + HtmlUtils.htmlEscape(texto == null ? "" : texto) + "</p>";
    }

    public static String parrafoHtml(String html) {
        return "<p style=\"margin:0 0 14px 0;font-size:14px;line-height:22px;color:#333333;\">"
                + (html == null ? "" : html) + "</p>";
    }

    public static String lista(List<String> items) {
        StringBuilder sb = new StringBuilder(
                "<ul style=\"margin:0 0 16px 20px;padding:0;font-size:14px;line-height:22px;color:#333333;\">");
        for (String item : items) {
            sb.append("<li style=\"margin:0 0 6px 0;\">")
                    .append(HtmlUtils.htmlEscape(item == null ? "" : item))
                    .append("</li>");
        }
        return sb.append("</ul>").toString();
    }

    public static String tabla(Map<String, String> datos) {
        StringBuilder sb = new StringBuilder("""
                <table role="presentation" width="100%%" cellpadding="0" cellspacing="0" border="0"
                       style="margin:0 0 18px 0;border-collapse:collapse;">
                """);
        for (Map.Entry<String, String> dato : datos.entrySet()) {
            sb.append("""
                    <tr>
                      <td style="width:38%%;padding:6px 12px 6px 0;font-size:13px;line-height:20px;color:#666666;vertical-align:top;">%s</td>
                      <td style="padding:6px 0;font-size:13px;line-height:20px;color:#222222;vertical-align:top;">%s</td>
                    </tr>
                    """.formatted(HtmlUtils.htmlEscape(dato.getKey()),
                    HtmlUtils.htmlEscape(dato.getValue() == null ? "No registrado" : dato.getValue())));
        }
        return sb.append("</table>").toString();
    }

    public static String boton(String url, String texto) {
        return """
                <table role="presentation" cellpadding="0" cellspacing="0" border="0" align="center" style="margin:20px auto 22px auto;">
                  <tr>
                    <td align="center" style="background:#C62828;border-radius:6px;">
                      <a href="%s" style="display:inline-block;padding:12px 26px;font-size:14px;line-height:20px;font-weight:bold;color:#ffffff;text-decoration:none;border-radius:6px;">%s</a>
                    </td>
                  </tr>
                </table>
                """.formatted(HtmlUtils.htmlEscape(url == null ? "#" : url),
                HtmlUtils.htmlEscape(texto == null ? "" : texto));
    }
}
