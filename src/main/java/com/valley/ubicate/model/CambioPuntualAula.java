package com.valley.ubicate.model;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "cambio_puntual_aula")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CambioPuntualAula {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ocupacion_id", nullable = false)
    private OcupacionEspacio ocupacion;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "espacio_anterior_id", nullable = false)
    private Espacio espacioAnterior;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "espacio_nuevo_id", nullable = false)
    private Espacio espacioNuevo;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "solicitado_por", nullable = false)
    private Usuario solicitadoPor;

    @Column(name = "fecha_cambio", nullable = false)
    private LocalDateTime fechaCambio;
}