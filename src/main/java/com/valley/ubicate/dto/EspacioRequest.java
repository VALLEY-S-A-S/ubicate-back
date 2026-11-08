package com.valley.ubicate.dto;

import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.valley.ubicate.validation.PisoDeserializer;

import jakarta.validation.constraints.Min;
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
public class EspacioRequest {

    @NotNull(message = "Este campo es obligatorio")
    private Integer tipoEspacioId;

    @NotBlank(message = "Este campo es obligatorio")
    @Size(max = 50, message = "El código no puede superar los 50 caracteres")
    private String codigo;

    @NotBlank(message = "Este campo es obligatorio")
    @Size(max = 150, message = "El nombre no puede superar los 150 caracteres")
    private String nombre;

    private Integer bloqueId;

    @Min(value = 1, message = "El piso debe ser mayor que 0")
    @JsonDeserialize(using = PisoDeserializer.class)
    private Integer piso;

    @Min(value = 1, message = "La capacidad debe ser mayor que 0")
    private Integer capacidad;

}
