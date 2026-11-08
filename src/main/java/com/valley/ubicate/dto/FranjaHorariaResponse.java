package com.valley.ubicate.dto;

import java.time.LocalTime;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

//@lady vidal
//representa una columna del horario (una franja de tiempo). El cliente usa
//horaInicio/horaFin para ubicar las ocupaciones en el eje horizontal.
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class FranjaHorariaResponse {

    private LocalTime horaInicio;
    private LocalTime horaFin;
    private String etiqueta;

}
