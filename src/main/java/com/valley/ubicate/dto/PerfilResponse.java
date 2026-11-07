package com.valley.ubicate.dto;

/** Perfil del principal autenticado; nunca incluye secretos de autenticación. */
public record PerfilResponse(Integer id, String nombre, String correoInstitucional, String rol,
        Integer sedeId, String codigoInstitucional, String programa) {}
