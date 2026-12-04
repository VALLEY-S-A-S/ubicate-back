package com.valley.ubicate.dto;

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
public class UnidadElementoResponse {

    private Integer unidadId;
    private String codigo;
    private Integer elementoId;
    private String elementoNombre;
    private String categoriaNombre;
    private String categoriaColor;
    private String categoriaIcono;
    private Integer espacioId;
    private String espacioCodigo;
    private String espacioNombre;
    private Boolean activo;
    private String notas;

}
