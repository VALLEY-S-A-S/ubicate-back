package com.valley.ubicate.dto;

import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.valley.ubicate.validation.PisosDeserializer;

import jakarta.validation.constraints.Max;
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
public class BloqueRequest {

    public static final int MAX_PISOS = 50;

    @NotBlank(message = "Este campo es obligatorio")
    @Size(max = 100, message = "El nombre no puede superar los 100 caracteres")
    private String nombre;

    @NotNull(message = "Este campo es obligatorio")
    @Min(value = 1, message = "El número de pisos debe ser mayor que 0")
    @Max(value = MAX_PISOS, message = "El número de pisos no puede superar 50")
    @JsonDeserialize(using = PisosDeserializer.class)
    private Integer pisos;

}
