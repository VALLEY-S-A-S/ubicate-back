package com.valley.ubicate.dto;

import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

//una franja que se quiere asignar a un espacio en el guardado por lote.
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AsignacionCambioRequest {

    @NotNull(message = "La franja es obligatoria")
    private Integer franjaId;

    @NotNull(message = "El espacio es obligatorio")
    private Integer espacioId;

}
