package com.valley.ubicate.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

//@esteban moreno
//dto de salida del listado de espacios, incluye ids y nombres de sus
//relaciones (sede, tipo, piso y bloque) para que el movil no tenga que
//hacer llamados extra; piso y bloque van nulos si el espacio no tiene piso
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class EspacioResponse {

    private Integer id;
    private String codigo;
    private String nombre;
    private String estado;
    private Integer sedeId;
    private String sedeNombre;
    private Integer tipoEspacioId;
    private String tipoEspacioNombre;
    private Integer pisoId;
    private Integer pisoNumero;
    private Integer bloqueId;
    private String bloqueNombre;
    private Integer capacidad;

    //@esteban moreno
    //indica si el espacio esta libre en el rango consultado (solo se puebla
    //cuando el cliente envia inicio/fin; null si no aplica disponibilidad)
    private Boolean disponible;

}
