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
public class NotificacionReservaResponse {

    private Integer id;
    private Integer reservaId;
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
    private String estadoReserva;
    private String tipoEvento;
    private String descripcionEvento;
    private LocalDateTime creadaEn;
    private LocalDateTime leidaEn;
}
