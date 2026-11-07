package com.valley.ubicate.dto;

import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

//@lady vidal
//cada instancia es una fila del horario (un espacio) e incluye la informacion
//del espacio para que el administrador pueda consultarla desde la grafica.
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class EspacioHorarioResponse {

    private Integer id;
    private String codigo;
    private String nombre;
    private String estado;
    private Integer tipoEspacioId;
    private String tipoEspacioNombre;
    private Integer pisoId;
    private Integer pisoNumero;
    private Integer bloqueId;
    private String bloqueNombre;
    private List<OcupacionHorarioResponse> ocupaciones;

}
