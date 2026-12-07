package com.valley.ubicate.dto;

import java.time.LocalDateTime;
import java.util.List;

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
public class ReporteResponse {

    private Integer id;
    private Integer espacioId;
    private String espacioNombre;
    private String espacioCodigo;
    private Integer bloqueId;
    private String bloqueNombre;
    private Integer pisoId;
    private Integer pisoNumero;
    private String sedeNombre;
    private Integer tipoAnomaliaId;
    private String tipoAnomaliaNombre;
    private Integer elementoId;
    private String elementoNombre;
    private Integer unidadId;
    private String unidadCodigo;
    private String descripcion;
    private String estado;
    private LocalDateTime creadoEn;
    private Integer reportadoPorId;
    private String reportadoPorNombre;
    private String reportadoPorCorreo;
    private String reportadoPorCodigoInstitucional;
    private String reportadoPorRol;
    private String reportadoPorPrograma;
    private Integer completadoPorId;
    private String completadoPorNombre;
    private String completadoPorCorreo;
    private String completadoPorCodigoInstitucional;
    private String completadoPorRol;
    private String completadoPorPrograma;
    private LocalDateTime completadoEn;
    private boolean tieneEvidencia;
    private List<EvidenciaReporteResponse> evidencias;
}
