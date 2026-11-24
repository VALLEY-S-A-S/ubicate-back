package com.valley.ubicate.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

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
public class ReservaResponse {

    private Integer id;
    private Integer espacioId;
    private String espacioNombre;
    private String espacioCodigo;
    private String tipoEspacioNombre;
    private String bloqueNombre;
    private Integer pisoNumero;
    private String sedeNombre;
    private LocalDate fecha;
    private LocalTime horaInicio;
    private LocalTime horaFin;
    private String descripcionEvento;
    private String estado;
    private LocalDateTime creadaEn;
    private LocalDateTime canceladaEn;
    // @juan david - fecha en que se libero la reserva, null si sigue activa o fue cancelada.
    private LocalDateTime liberadaEn;

}
