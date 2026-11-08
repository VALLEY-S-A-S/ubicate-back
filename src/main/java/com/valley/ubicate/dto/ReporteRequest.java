package com.valley.ubicate.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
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
public class ReporteRequest {

    @NotNull(message = "El bloque es obligatorio")
    private Integer bloqueId;

    @NotNull(message = "El piso es obligatorio")
    private Integer pisoId;

    @NotNull(message = "El espacio es obligatorio")
    private Integer espacioId;

    @NotNull(message = "El tipo de anomalia es obligatorio")
    private Integer tipoAnomaliaId;

    private Integer elementoId;

    @NotBlank(message = "La descripcion es obligatoria")
    @Size(max = 500, message = "La descripcion no puede superar los 500 caracteres")
    private String descripcion;
}
