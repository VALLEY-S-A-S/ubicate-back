package com.valley.ubicate.security;

import com.valley.ubicate.model.EstadoUsuario;
import com.valley.ubicate.model.Usuario;
import java.util.Set;

/** Política de roles persistidos. ADMINISTRADOR se conserva por compatibilidad. */
public final class RolesUsuario {
    public static final Set<String> ADMINISTRACION = Set.of("ADMIN", "ADMINISTRADOR");
    public static final Set<String> RESERVAS = Set.of("ADMIN", "ADMINISTRADOR", "ESTUDIANTE", "DOCENTE", "TECNICO", "LOGISTICA", "PERSONAL");
    public static final Set<String> CONOCIDOS = Set.of("ADMIN", "ADMINISTRADOR", "ESTUDIANTE", "DOCENTE", "TECNICO", "LOGISTICA", "PERSONAL");
    public static final Set<String> REPORTES_CREADORES = Set.of("ADMIN", "ADMINISTRADOR", "ESTUDIANTE", "DOCENTE", "TECNICO", "LOGISTICA", "PERSONAL");
    public static final Set<String> REPORTES_LECTURA = Set.of("ADMIN", "ADMINISTRADOR", "ESTUDIANTE", "DOCENTE", "TECNICO", "LOGISTICA", "PERSONAL");
    public static final Set<String> REPORTES_ATENCION = Set.of("ADMIN", "ADMINISTRADOR", "LOGISTICA");
    public static final Set<String> REPORTES_PENDIENTES = Set.of("ADMIN", "ADMINISTRADOR", "LOGISTICA");
    public static final Set<String> REPORTES_COMPLETAR = Set.of("ADMIN", "ADMINISTRADOR", "LOGISTICA");
    public static final Set<String> ASEO = Set.of("ADMIN", "ADMINISTRADOR", "LOGISTICA");
    //@esteban moreno
    //mis horarios: lectura del horario propio para estudiantes y docentes
    public static final Set<String> HORARIOS_MIOS = Set.of("ESTUDIANTE", "DOCENTE");
    //@esteban moreno
    //seguimiento de grupos: solo el estudiante guarda su propia seleccion
    public static final Set<String> HORARIOS_SEGUIMIENTO = Set.of("ESTUDIANTE");
    private RolesUsuario() {}

    public static boolean conocido(String rol) { return rol != null && CONOCIDOS.contains(rol); }
    public static boolean habilitado(Usuario usuario) {
        return usuario != null && usuario.isActivo() && usuario.getEstadoUsuario() == EstadoUsuario.VERIFICADO
                && !usuario.isRequiereDefinirContrasenia() && usuario.getRol() != null
                && conocido(usuario.getRol().getNombre());
    }
}
