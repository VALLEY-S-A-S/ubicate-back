package com.valley.ubicate.dto;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

//@lady vidal
//respuesta del horario semanal de asignaciones: dias y franjas en el eje
//horizontal y espacios (con sus ocupaciones) en el eje vertical. mensaje solo
//se llena cuando los filtros no arrojan resultados.
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class HorarioResponse {

    private Integer sedeId;
    private String sedeNombre;
    private LocalDate fechaInicioSemana;
    private LocalDate fechaFinSemana;
    private LocalTime horaInicio;
    private LocalTime horaFin;
    private List<DiaHorarioResponse> dias;
    private List<FranjaHorariaResponse> franjas;
    private List<EspacioHorarioResponse> espacios;
    private String mensaje;

}
