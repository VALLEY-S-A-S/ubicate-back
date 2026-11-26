package com.valley.ubicate.dto;

import java.time.LocalDateTime;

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
public class AuditoriaReservaEventoResponse {

    private Integer eventoId;
    private Integer reservaId;
    private String tipoEvento;
    private LocalDateTime fechaEvento;

    private String responsableNombre;
    private String responsableCodigo;
    private String rol;

    private LocalDateTime inicio;
    private LocalDateTime fin;

    private String torre;
    private Integer piso;
    private String aula;
    private String espacioCodigo;
    private String tipoEspacio;

    private String descripcion;
    private String situacion;

    private String actorNombre;
}
