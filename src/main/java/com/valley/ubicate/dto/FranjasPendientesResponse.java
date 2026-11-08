package com.valley.ubicate.dto;

import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

//datos de contexto y lista de franjas academicas que aun no tienen espacio.
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class FranjasPendientesResponse {

    private Integer periodoId;
    private String periodoNombre;

    private List<FranjaPendienteResponse> franjas;
    private String mensaje;

}
