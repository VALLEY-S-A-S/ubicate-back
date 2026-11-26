package com.valley.ubicate.model;

import com.valley.ubicate.enums.TipoEventoCambioAula;
import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDate;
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

    // Legado: la ocupación ya materializada de la que nació el cambio. Es nula
    // en los eventos nuevos, que se ligarán directamente a franja + fecha_clase.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ocupacion_id")
    private OcupacionEspacio ocupacion;

    // Contexto de la ocurrencia: franja recurrente y fecha concreta de la clase.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "franja_id")
    private FranjaAcademica franja;

    @Column(name = "fecha_clase")
    private LocalDate fechaClase;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_evento", nullable = false)
    private TipoEventoCambioAula tipoEvento;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "espacio_anterior_id", nullable = false)
    private Espacio espacioAnterior;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "espacio_nuevo_id", nullable = false)
    private Espacio espacioNuevo;

    // Salón habitual de la franja en la fecha del evento; el doble bloqueo
    // ocupa este salón y el nuevo mientras el último evento sea un CAMBIO.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "espacio_habitual_id")
    private Espacio espacioHabitual;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "solicitado_por", nullable = false)
    private Usuario solicitadoPor;

    @Column(name = "fecha_cambio", nullable = false)
    private LocalDateTime fechaCambio;
}