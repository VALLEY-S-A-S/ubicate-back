package com.valley.ubicate.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

//@esteban moreno
//se usa clase con lombok en vez de record porque venimos manejando los dto
//asi desde la materia de desarrollo de software 1 y para aprovechar lombok
//dto de salida del login, contiene el token jwt y los datos basicos del
//usuario para que el cliente identifique quien inicio sesion
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AuthResponse {

    private String token;
    private Integer id;
    private String correoInstitucional;
    private String nombre;
    private String rol;
    private Integer sedeId;
    private String codigoInstitucional;
    private String programa;
    private String nombres;
    private String apellidos;
    private String cedulaOCodigo;
    private String cargo;
    private String documentoIdentidad;

}
