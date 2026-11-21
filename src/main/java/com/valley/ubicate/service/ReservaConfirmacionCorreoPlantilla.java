package com.valley.ubicate.service;

import java.util.Map;

import org.springframework.web.util.HtmlUtils;

/**
 * Plantilla exclusiva para la confirmacion de reservas de salon. Mantiene el
 * diseno aislado del resto de correos y usa el logo rojo institucional de
 * Ubicate como imagen incrustada.
 */
public final class ReservaConfirmacionCorreoPlantilla {

    public static final String LOGO_RECURSO = "logo_rojo_ubicate.png";
    public static final String LOGO_CONTENT_ID = "logoUbicateReserva";

    private static final String ROJO = "#B91C1C";
    private static final String ROJO_OSCURO = "#991B1B";
    private static final String TEXTO = "#1F2937";
    private static final String TEXTO_SUAVE = "#4B5563";
    private static final String BORDE = "#E5E7EB";
    private static final String FONDO = "#F3F4F6";

    private ReservaConfirmacionCorreoPlantilla() {
    }

    public static String documento(String titulo, String saludo, String introduccion,
            Map<String, String> detalle, String nota, String urlIngreso) {
        String tituloSeguro = esc(titulo);
        String saludoSeguro = esc(saludo);
        String introduccionSegura = esc(introduccion);
        String notaSegura = esc(nota);
        String filas = filas(detalle);
        String boton = boton(urlIngreso);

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
                    __TITULO__: revisa los detalles de la reserva.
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
                          <tr>
                            <td style="padding:24px 32px 0 32px;">
                              <p style="margin:0 0 8px 0;font-size:16px;line-height:24px;font-weight:bold;color:#1F2937;">__SALUDO__</p>
                              <p style="margin:0;font-size:14px;line-height:22px;color:#4B5563;">Estos son los datos registrados para la reserva:</p>
                            </td>
                          </tr>
                          <tr>
                            <td style="padding:20px 32px 0 32px;">
                              <table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0"
                                     style="background:#FFFFFF;border:1px solid #E5E7EB;border-radius:12px;">
                                <tr>
                                  <td style="padding:18px 20px 4px 20px;">
                                    <table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0">
                                      <tr>
                                        <td valign="middle" style="font-size:16px;line-height:22px;font-weight:bold;color:#111827;">Información de la reserva</td>
                                        <td align="right" valign="middle">
                                          <span style="display:inline-block;padding:5px 12px;background:#FEE2E2;border-radius:999px;font-size:11px;line-height:16px;font-weight:bold;color:#991B1B;text-transform:uppercase;">Confirmada</span>
                                        </td>
                                      </tr>
                                    </table>
                                  </td>
                                </tr>
                                <tr>
                                  <td style="padding:8px 20px 16px 20px;">
                                    <table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0">
                __FILAS__
                                    </table>
                                  </td>
                                </tr>
                              </table>
                            </td>
                          </tr>
                          <tr>
                            <td style="padding:20px 32px 0 32px;">
                              <table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0"
                                     style="background:#F9FAFB;border-left:4px solid #B91C1C;border-radius:0 8px 8px 0;">
                                <tr>
                                  <td style="padding:16px 18px;">
                                    <p style="margin:0 0 4px 0;font-size:13px;line-height:20px;font-weight:bold;color:#111827;">¿Qué sigue?</p>
                                    <p style="margin:0;font-size:13px;line-height:21px;color:#4B5563;">__NOTA__</p>
                                  </td>
                                </tr>
                              </table>
                            </td>
                          </tr>
                __BOTON__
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
                .replace("__SALUDO__", saludoSeguro)
                .replace("__FILAS__", filas)
                .replace("__NOTA__", notaSegura)
                .replace("__BOTON__", boton);
    }

    private static String filas(Map<String, String> detalle) {
        if (detalle == null || detalle.isEmpty()) {
            return "";
        }
        StringBuilder filas = new StringBuilder();
        detalle.forEach((etiqueta, valor) -> {
            filas.append("""
                    <tr>
                      <td valign="top" style="width:34%;padding:11px 14px 11px 0;border-bottom:1px solid #F1F5F9;font-size:13px;line-height:20px;font-weight:bold;color:#374151;">__ETIQUETA__</td>
                      <td valign="top" style="padding:11px 0;border-bottom:1px solid #F1F5F9;font-size:13px;line-height:20px;color:#111827;">__VALOR__</td>
                    </tr>
                    """.replace("__ETIQUETA__", esc(etiqueta))
                    .replace("__VALOR__", esc(valor == null ? "No registrado" : valor)));
        });
        return filas.toString();
    }

    private static String boton(String urlIngreso) {
        if (urlIngreso == null || urlIngreso.isBlank()) {
            return "";
        }
        return """
                <tr>
                  <td align="center" style="padding:26px 32px 0 32px;">
                    <table role="presentation" cellpadding="0" cellspacing="0" border="0" align="center">
                      <tr>
                        <td align="center" style="background:#B91C1C;border-radius:8px;">
                          <a href="__URL__" style="display:inline-block;padding:13px 30px;font-family:Arial,Helvetica,sans-serif;font-size:14px;line-height:20px;font-weight:bold;color:#FFFFFF;text-decoration:none;border-radius:8px;">Ingresar a Ubícate</a>
                        </td>
                      </tr>
                    </table>
                  </td>
                </tr>
                """.replace("__URL__", esc(urlIngreso));
    }

    private static String esc(String valor) {
        return HtmlUtils.htmlEscape(valor == null ? "" : valor);
    }
}
