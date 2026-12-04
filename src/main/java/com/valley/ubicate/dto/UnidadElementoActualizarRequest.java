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
public class UnidadElementoActualizarRequest {

    @NotBlank(message = "El código es obligatorio")
    @Size(max = 100, message = "El código no puede superar los 100 caracteres")
    private String codigo;

    @NotNull(message = "El elemento es obligatorio")
    private Integer elementoId;

    @NotNull(message = "El espacio es obligatorio")
    private Integer espacioId;

}
