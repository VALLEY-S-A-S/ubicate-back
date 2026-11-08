package com.valley.ubicate.dto;

import java.time.LocalTime;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

//franja academica que todavia no tiene un espacio asignado. Incluye los
//datos academicos necesarios para mostrarla y filtrarla en el panel izquierdo
//del modulo de asignaciones.
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class FranjaPendienteResponse {

    private Integer id;
    private Integer diaSemana;
    private String diaNombre;
    private LocalTime horaInicio;
    private LocalTime horaFin;
    private String etiqueta;

    private Integer docenteId;
    private String docenteNombre;

    private Integer asignaturaId;
    private String asignaturaCodigo;
    private String asignaturaNombre;

    private Integer grupoId;
    private String grupoCodigo;

    private Integer programaId;
    private String programaNombre;

    private Integer periodoId;
    private String periodoNombre;

    private String estado;

}
