package com.valley.ubicate.dto;

import java.time.LocalTime;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

//@lady vidal
//una ocupacion es una celda no vacia del horario academico. diaSemana indica
//en que columna del horario semanal se dibuja y tipo permite al cliente
//pintarlas de forma distinta.
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class OcupacionHorarioResponse {

    private Integer id;
    private Integer franjaId;
    private String tipo;
    private Integer diaSemana;
    private LocalTime horaInicio;
    private LocalTime horaFin;
    private String titulo;
    private String descripcion;
    private String asignaturaCodigo;
    private String grupoCodigo;
    private String docenteNombre;
    private String programaNombre;

}
