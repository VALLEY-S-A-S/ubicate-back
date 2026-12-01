package com.valley.ubicate.controller;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.valley.ubicate.dto.AuthResponse;
import com.valley.ubicate.dto.LoginRequest;
import com.valley.ubicate.dto.LogoutRequest;
import com.valley.ubicate.dto.RegisterRequest;
import com.valley.ubicate.dto.ResendVerificationRequest;
import com.valley.ubicate.service.AuthService;

import jakarta.validation.Valid;
import java.util.Map;

//@esteban moreno
//controlador de autenticacion, solo expone el endpoint de login y delega
//toda la logica al servicio, aqui se trata unicamente la capa http
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    //@esteban moreno
    //inyeccion de dependencias por constructor
    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    //@esteban moreno
    //endpoint de login, recibe las credenciales y devuelve el token con los
    //datos del usuario, la logica vive en el servicio
    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
        return ResponseEntity.ok(authService.login(request));
    }

    @GetMapping("/me")
    public ResponseEntity<com.valley.ubicate.dto.PerfilResponse> me(java.security.Principal principal) {
        return ResponseEntity.ok().header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(authService.me(principal.getName()));
    }

    // lady vidal - endpoint para que el usuario active o desactive notificaciones por correo
    @PatchMapping("/me/preferencias-notificaciones")
    public ResponseEntity<com.valley.ubicate.dto.PreferenciaNotificacionResponse> actualizarPreferenciaNotificaciones(
            @Valid @RequestBody com.valley.ubicate.dto.PreferenciaNotificacionRequest request,
            java.security.Principal principal) {
        return ResponseEntity.ok().header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(authService.actualizarPreferenciaNotificaciones(principal.getName(), request));
    }

    //@santiago montenegro
    //endpoint de logout, recibe el correo institucional y cierra la sesión
    //incrementando el tokenVersion, invalidando tokens JWT anteriores
    @PostMapping("/logout")
    public ResponseEntity<Map<String, String>> logout(@Valid @RequestBody LogoutRequest request, java.security.Principal principal) {
        authService.logout(principal.getName(), request.getCorreoInstitucional());
        return ResponseEntity.ok(Map.of("message", "Sesión Cerrada"));
    }

    @PostMapping("/change-password")
    public ResponseEntity<Map<String, String>> changePassword(
            @Valid @RequestBody com.valley.ubicate.dto.ChangePasswordRequest request,
            java.security.Principal principal) {
        authService.changePassword(principal.getName(), request);
        return ResponseEntity.ok(Map.of("message", "Contraseña actualizada correctamente."));
    }

    //@juan david - solicitud de recuperacion con respuesta generica.
    @PostMapping("/forgot-password")
    public ResponseEntity<Map<String, String>> forgotPassword(
            @Valid @RequestBody com.valley.ubicate.dto.ForgotPasswordRequest request) {
        authService.requestPasswordReset(request.getCorreoInstitucional());
        return ResponseEntity.ok(Map.of("message",
                "Si el correo está registrado, recibirás un enlace para restablecer tu contraseña."));
    }

    //@juan david - consume el token de un solo uso y actualiza la contraseña.
    @PostMapping("/reset-password")
    public ResponseEntity<Map<String, String>> resetPassword(
            @Valid @RequestBody com.valley.ubicate.dto.ResetPasswordRequest request) {
        authService.resetPassword(request.getToken(), request.getContraseniaNueva());
        return ResponseEntity.ok(Map.of("message",
                "Contraseña actualizada correctamente. Ya puedes iniciar sesión."));
    }

    @GetMapping("/bootstrap-status")
    public ResponseEntity<Map<String, Boolean>> bootstrapStatus() {
        return ResponseEntity.ok().header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(Map.of("requiresSetup", authService.requiresSetup()));
    }

    @PostMapping("/register")
    public ResponseEntity<Map<String, String>> register(@Valid @RequestBody RegisterRequest request,
            @RequestHeader(value = "X-Bootstrap-Key", required = false) String bootstrapKey) {
        authService.register(request, bootstrapKey);
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("message", "Administrador creado correctamente. Ya puedes iniciar sesión."));
    }

    @PostMapping("/activate")
    public ResponseEntity<Map<String,String>> activate(@Valid @RequestBody com.valley.ubicate.dto.ActivateRequest request) {
        return ResponseEntity.ok().header(HttpHeaders.CACHE_CONTROL, "no-store").body(authService.activate(request));
    }

    @PostMapping("/activation-info")
    public ResponseEntity<com.valley.ubicate.dto.ActivationInfoResponse> activationInfo(
            @Valid @RequestBody com.valley.ubicate.dto.ActivationInfoRequest request) {
        return ResponseEntity.ok().header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(authService.activationInfo(request.getToken()));
    }

    @GetMapping("/verify")
    public ResponseEntity<String> verify(@RequestParam("token") String token) {
        String result = authService.verify(token);
        boolean exito = "OK".equals(result);

        String titulo = exito ? "¡Cuenta verificada!" : "Enlace inválido o expirado";
        String mensaje = exito
                ? "Tu cuenta ha sido activada correctamente. Ya puedes regresar a la aplicación e iniciar sesión."
                : "El enlace de verificación no es válido, ha expirado o ya fue utilizado.";
        String colorEncabezado = exito ? "#C62828" : "#D32F2F";

        String html = """
        <!DOCTYPE html>
        <html lang="es">
        <head>
            <meta charset="UTF-8">
            <meta name="viewport" content="width=device-width, initial-scale=1.0">
            <title>Verificación de Cuenta - Ubícate</title>
        </head>
        <body style="margin: 0; padding: 0; background-color: #F4F6F9; font-family: 'Segoe UI', Tahoma, Geneva, Verdana, sans-serif; display: flex; justify-content: center; align-items: center; min-height: 100vh;">
            <div style="background-color: #FFFFFF; width: 90%%; max-width: 450px; border-radius: 16px; overflow: hidden; box-shadow: 0 10px 25px rgba(0,0,0,0.1); text-align: center;">
                <div style="background-color: %s; padding: 30px 20px;">
                    <h1 style="color: #FFFFFF; margin: 0; font-size: 24px; font-weight: 700;">Ubícate Univalle</h1>
                </div>
                <div style="padding: 40px 30px;">
                    <h2 style="color: #333333; margin-top: 0; font-size: 20px;">%s</h2>
                    <p style="color: #666666; font-size: 15px; line-height: 1.6; margin-bottom: 0;">%s</p>
                </div>
                <div style="background-color: #FAFAFA; padding: 15px; border-top: 1px solid #EEEEEE; font-size: 12px; color: #999999;">
                    © Universidad del Valle - Proyecto Ubícate
                </div>
            </div>
        </body>
        </html>
        """.formatted(colorEncabezado, titulo, mensaje);

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_TYPE, MediaType.TEXT_HTML_VALUE + ";charset=UTF-8")
                .body(html);
    }

    @PostMapping("/resend-verification")
    public ResponseEntity<Map<String, String>> resendVerification(@Valid @RequestBody ResendVerificationRequest request) {
        authService.resendVerification(request.getCorreoInstitucional());
        return ResponseEntity.ok(Map.of("message", "Si el correo existe y no ha sido verificado, se enviará un nuevo enlace de verificación."));
    }
}
