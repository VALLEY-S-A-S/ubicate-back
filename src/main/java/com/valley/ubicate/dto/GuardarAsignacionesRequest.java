package com.valley.ubicate.dto;

import java.util.List;

import jakarta.validation.Valid;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

//cambios pendientes que envia el boton Guardar del modulo de asignaciones.
//crear contiene las franjas que pasaron al horario y eliminar las asignaciones
//que se devolvieron al panel de pendientes.
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class GuardarAsignacionesRequest {

    @Valid
    private List<AsignacionCambioRequest> crear;

    private List<Integer> eliminar;

}
