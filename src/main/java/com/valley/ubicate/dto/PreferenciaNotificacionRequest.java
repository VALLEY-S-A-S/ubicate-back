package com.valley.ubicate.dto;

import jakarta.validation.constraints.NotNull;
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
public class PreferenciaNotificacionRequest {

    // lady vidal - indica si el usuario desea recibir notificaciones por correo no relacionadas con seguridad
    @NotNull(message = "La preferencia de notificaciones es obligatoria")
    private Boolean notificacionesActivas;
}
