package com.valley.ubicate.model;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "inventario_espacio")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class InventarioEspacio {

    @EmbeddedId
    private InventarioEspacioId id;

    @MapsId("espacioId")
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "espacio_id", nullable = false)
    private Espacio espacio;

    @MapsId("elementoId")
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "elemento_id", nullable = false)
    private ElementoCatalogo elemento;

    @Column(name = "cantidad", nullable = false)
    private Integer cantidad;
}