package com.valley.ubicate.model;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.*;
import java.io.Serializable;

@Embeddable
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class InventarioEspacioId implements Serializable {

    @Column(name = "espacio_id")
    private Integer espacioId;

    @Column(name = "elemento_id")
    private Integer elementoId;
}