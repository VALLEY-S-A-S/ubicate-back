package com.valley.ubicate.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

//@santiago montenegro
//se usa clase con lombok en vez de record porque venimos manejando los dto
//asi desde la materia de desarrollo de software 1 y para aprovechar lombok
//dto de salida del logout, el cliente envia el correo institucional para
//identificar cual usuario está cerrando sesión
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class LogoutRequest {

    //@esteban se agrega @NotBlank para que el logout tambien rechace un
    //correo vacio con el mismo formato de respuesta que el login
    @NotBlank(message = "El correo institucional es obligatorio")
    @Email(message = "El correo institucional no tiene un formato valido")
    private String correoInstitucional;
}