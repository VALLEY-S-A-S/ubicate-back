package com.valley.ubicate.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

//resultado del guardado por lote de asignaciones.
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class GuardarAsignacionesResponse {

    private int creadas;
    private int eliminadas;
    private String mensaje;

}
