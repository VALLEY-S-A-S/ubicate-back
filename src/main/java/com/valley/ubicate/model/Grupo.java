package com.valley.ubicate.model;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "grupo")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Grupo {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "programa_id", nullable = false)
    private Programa programa;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "asignatura_id", nullable = false)
    private Asignatura asignatura;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "periodo_id", nullable = false)
    private PeriodoAcademico periodo;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "docente_id", nullable = false)
    private Usuario docente;

    @Column(name = "codigo", nullable = false)
    private String codigo;

    @Column(name = "numero_grupo")
    private String numeroGrupo;

    @Column(name = "cupo")
    private Integer cupo;

    @Column(name = "jornada")
    private String jornada;

    @Column(name = "modalidad")
    private String modalidad;

    @Column(name = "semestre")
    private Integer semestre;

    @Column(name = "requiere_sala_sistemas", nullable = false)
    private boolean requiereSalaSistemas;
}