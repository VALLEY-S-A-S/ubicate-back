package com.valley.ubicate.security;

import com.valley.ubicate.model.EstadoUsuario;
import com.valley.ubicate.model.Usuario;
import java.util.Set;

/** Política de roles persistidos. ADMINISTRADOR se conserva por compatibilidad. */
public final class RolesUsuario {
    public static final Set<String> ADMINISTRACION = Set.of("ADMIN", "ADMINISTRADOR");
    public static final Set<String> RESERVAS = Set.of("ADMIN", "ADMINISTRADOR", "ESTUDIANTE", "DOCENTE");
    public static final Set<String> CONOCIDOS = Set.of("ADMIN", "ADMINISTRADOR", "ESTUDIANTE", "DOCENTE", "LOGISTICA", "OPERARIO", "PERSONAL");
    private RolesUsuario() {}

    public static boolean conocido(String rol) { return rol != null && CONOCIDOS.contains(rol); }
    public static boolean habilitado(Usuario usuario) {
        return usuario != null && usuario.getEstadoUsuario() == EstadoUsuario.VERIFICADO
                && !usuario.isRequiereDefinirContrasenia() && usuario.getRol() != null
                && conocido(usuario.getRol().getNombre());
    }
}
