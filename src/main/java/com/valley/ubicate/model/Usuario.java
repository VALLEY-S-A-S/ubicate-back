package com.valley.ubicate.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;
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

    @Column(name = "nombre", nullable = false, length = 301)
    private String nombre;
    @Column(length = 150) private String nombres;
    @Column(length = 150) private String apellidos;
    @Column(name = "cedula_o_codigo", length = 50) private String cedulaOCodigo;
    @Column(length = 80) private String cargo;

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
    //@esteban moreno
    //se añadio campo contrasenia hash para evaluar
    //las credenciales y no guardar en texto plano
    //como buen programador
    @Column(name = "contrasenia_hash", nullable = false)
    private  String contraseniaHash;
    //@esteban moreno
    //estado usuario añadido para solamente 
    //dejar iniciar sesion a las perosnas
    //o usuarios con estado verificado como buen programador.
    @Enumerated(EnumType.STRING)
    @Column (name = "estado_usuario", nullable = false, length = 30)
    private EstadoUsuario estadoUsuario;

    @Column(name = "requiere_definir_contrasenia", nullable = false)
    private boolean requiereDefinirContrasenia;

    @Column(name = "token_version", nullable = false)
    private Integer tokenVersion = 0;

    @Column(name = "notificaciones_activas", nullable = false)
    private Boolean notificacionesActivas;

    // Vigencia de la cuenta dentro del periodo académico. Es independiente de
    // estadoUsuario: activar un periodo desactiva cuentas y la importación las
    // reactiva; una suspensión por sanción se conserva aparte.
    @Builder.Default
    @Column(name = "activo", nullable = false)
    private boolean activo = true;

    @Column(name = "desactivado_en")
    private LocalDateTime desactivadoEn;

    @Column(name = "motivo_desactivacion", length = 40)
    private String motivoDesactivacion;
}
