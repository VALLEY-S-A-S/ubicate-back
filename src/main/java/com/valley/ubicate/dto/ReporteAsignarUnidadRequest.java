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
public class ReporteAsignarUnidadRequest {

    // null indica que se quita la unidad asignada al reporte.
    private Integer unidadId;
}
