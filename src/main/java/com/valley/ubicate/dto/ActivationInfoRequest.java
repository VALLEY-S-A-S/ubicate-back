package com.valley.ubicate.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.*;

// Sin toString: el token no debe aparecer en los logs del lector JSON.
@Getter @Setter @NoArgsConstructor @AllArgsConstructor
public class ActivationInfoRequest {
    @NotBlank(message = "El token es obligatorio")
    private String token;
}
