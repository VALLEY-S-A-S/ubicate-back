package com.valley.ubicate.dto;

import java.time.LocalDate;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

//@lady vidal
//representa una columna del horario semanal (un dia). El cliente usa
//diaSemana para ubicar las ocupaciones y fecha para mostrar el dia exacto.
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DiaHorarioResponse {

    private Integer diaSemana;
    private String nombre;
    private LocalDate fecha;

}
