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
public class ElementoCatalogoResponse {

    private Integer id;
    private String nombre;
    private Integer categoriaId;
    private String categoriaNombre;
    private String categoriaColor;
    private String categoriaIcono;
    private Boolean activo;

}
