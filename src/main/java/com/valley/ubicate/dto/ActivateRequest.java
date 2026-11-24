package com.valley.ubicate.dto;
import jakarta.validation.constraints.NotBlank;
import lombok.*;
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class ActivateRequest {
    @NotBlank(message = "El token es obligatorio") private String token;
    @NotBlank(message = "La contraseña es obligatoria") private String contrasenia;
}
