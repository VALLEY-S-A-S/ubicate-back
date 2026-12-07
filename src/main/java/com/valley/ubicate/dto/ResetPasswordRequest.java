package com.valley.ubicate.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ResetPasswordRequest {

    @NotBlank(message = "El token es obligatorio")
    @Pattern(regexp = "[0-9a-f]{64}", message = "El token no es valido")
    private String token;

    @NotBlank(message = "La nueva contraseña es obligatoria")
    private String contraseniaNueva;
}
