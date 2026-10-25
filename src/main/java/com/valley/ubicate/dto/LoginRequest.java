package com.valley.ubicate.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

//@esteban moreno
//se usa clase con lombok en vez de record porque venimos manejando los dto
//asi desde la materia de desarrollo de software 1 y para aprovechar lombok
//dto de entrada del login, el cliente envia el correo institucional y la
//contrasenia, se validan para evitar campos vacios o mal formados
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class LoginRequest {

    @NotBlank(message = "El correo institucional es obligatorio")
    @Email(message = "El correo institucional no tiene un formato valido")
    private String correoInstitucional;

    @NotBlank(message = "La contrasenia es obligatoria")
    private String contrasenia;

}
