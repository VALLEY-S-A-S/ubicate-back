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
public class InventarioItemResponse {

    private Integer elementoId;
    private String nombre;
    private String categoriaNombre;
    private String categoriaColor;
    private String categoriaIcono;
    private Integer cantidad;
    private Boolean activo;

}
