package com.valley.ubicate.model;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "notificacion")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Notificacion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "destinatario_id", nullable = false)
    private Usuario destinatario;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ocupacion_id", nullable = false)
    private OcupacionEspacio ocupacion;

    @Column(name = "mensaje", nullable = false)
    private String mensaje;

    @Column(name = "creada", nullable = false)
    private LocalDateTime creada;

    @Column(name = "leida")
    private LocalDateTime leida;
}