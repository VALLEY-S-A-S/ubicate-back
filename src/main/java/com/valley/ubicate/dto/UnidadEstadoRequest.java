package com.valley.ubicate.dto;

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
public class UnidadEstadoRequest {

    @NotNull(message = "El estado es obligatorio")
    private Boolean activo;

    @Size(max = 300, message = "El motivo no puede superar los 300 caracteres")
    private String nota;

}
