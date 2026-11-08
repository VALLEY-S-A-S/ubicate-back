package com.valley.ubicate.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.NotBlank;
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
public class RegisterRequest {

    @NotBlank(message = "El nombre es obligatorio")
    @Size(max = 150, message = "El nombre debe tener máximo 150 caracteres")
    private String nombre;

    @NotBlank(message = "El correo institucional es obligatorio")
    @Email(message = "El correo institucional no tiene un formato valido")
    @Size(max = 150, message = "El correo debe tener máximo 150 caracteres")
    private String correoInstitucional;

    @NotBlank(message = "La contrasenia es obligatoria")
    private String contrasenia;
}
