package com.valley.ubicate.model;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "usuario")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Usuario {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "rol_id", nullable = false)
    private Rol rol;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "sede_id", nullable = false)
    private Sede sede;

    @Column(name = "nombre", nullable = false)
    private String nombre;

    @Column(name = "correo_institucional", unique = true, nullable = false)
    private String correoInstitucional;

    @Column(name = "codigo_institucional")
    private String codigoInstitucional;

    @Column(name = "documento_identidad")
    private String documentoIdentidad;

    @Column(name = "idioma_preferido")
    private String idiomaPreferido;

    @Column(name = "tema_preferido")
    private String temaPreferido;

    @Column(name = "contrasenia_hash", nullable = false)
    private  String contraseniaHash;

    @Enumerated(EnumType.STRING)
    @Column (name = "estado_usuario", nullable = false, length = 30)
    private EstadoUsuario estadoUsuario;

    @Column(name = "notificaciones_activas", nullable = false)
    private Boolean notificacionesActivas;
}