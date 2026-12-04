package com.valley.ubicate.model;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "reporte")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Reporte {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "espacio_id", nullable = false)
    private Espacio espacio;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "tipo_anomalia_id", nullable = false)
    private TipoAnomalia tipoAnomalia;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "elemento_id")
    private ElementoCatalogo elemento;

    @Column(name = "elemento_nombre", length = 150)
    private String elementoNombre;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "unidad_id")
    private UnidadElemento unidad;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reportado_por", nullable = false)
    private Usuario reportadoPor;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "asignado_a")
    private Usuario asignadoA;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "completado_por")
    private Usuario completadoPor;

    @Column(name = "descripcion", nullable = false)
    private String descripcion;

    @Column(name = "estado")
    private String estado; // TODO: convertir a enum cuando se definan los valores

    @Column(name = "creado_en", nullable = false)
    private LocalDateTime creadoEn;

    @Column(name = "completado_en")
    private LocalDateTime completadoEn;
}