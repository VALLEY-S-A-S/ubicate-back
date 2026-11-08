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
public class NotificacionReporteResponse {

    private Integer id;
    private Integer reporteId;
    private String espacioNombre;
    private String espacioCodigo;
    private String bloqueNombre;
    private Integer pisoNumero;
    private String sedeNombre;
    private Integer tipoAnomaliaId;
    private String tipoAnomaliaNombre;
    private String elementoNombre;
    private String descripcion;
    private String estado;
    private String reportadoPorNombre;
    private LocalDateTime reporteCreadoEn;
    private LocalDateTime creadaEn;
    private LocalDateTime leidaEn;
    private String completadoPorNombre;
    private LocalDateTime completadoEn;
    private boolean tieneEvidencia;
}
