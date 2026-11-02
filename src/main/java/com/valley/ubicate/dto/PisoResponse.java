package com.valley.ubicate.dto;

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
public class PisoResponse {

    private Integer id;
    private Integer numero;
    private Integer bloqueId;
    private String bloqueNombre;

}
