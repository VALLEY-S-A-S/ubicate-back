package com.valley.ubicate.model;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "importacion_usuario_fila")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ImportacionUsuarioFila {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "importacion_id", nullable = false)
    private ImportacionUsuario importacion;

    @Column(name = "numero_fila", nullable = false)
    private int numeroFila;
    @Column(name = "item_origen", length = 50) private String itemOrigen;

    // Un usuario puede aparecer en varios lotes (semestres), por eso no es único.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "usuario_id", nullable = false)
    private Usuario usuario;

    // NUEVO, REACTIVADO, ACTUALIZADO o SUSPENDIDO: se persiste para conservar
    // el resultado histórico aunque la cuenta cambie después.
    @Column(name = "resultado", length = 20)
    private String resultado;
}
