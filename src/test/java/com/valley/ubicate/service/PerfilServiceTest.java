package com.valley.ubicate.service;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.valley.ubicate.exception.InvalidCredentialsException;
import com.valley.ubicate.model.*;
import com.valley.ubicate.repository.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PerfilServiceTest {
    @Mock UsuarioRepository users;
    @Mock MatriculaRepository matriculas;
    @InjectMocks AuthService service;
    Usuario usuario(String rol) {
        return Usuario.builder().id(7).nombre("Usuario").correoInstitucional("test@correounivalle.edu.co")
                .estadoUsuario(EstadoUsuario.VERIFICADO).rol(Rol.builder().nombre(rol).build())
                .sede(Sede.builder().id(1).build()).codigoInstitucional("1234567").nombres("Ana").apellidos("Perez").cedulaOCodigo("001234").cargo("TECNICO").build();
    }
    @ParameterizedTest @ValueSource(strings={"ADMIN","ADMINISTRADOR","ESTUDIANTE","DOCENTE","LOGISTICA","OPERARIO","PERSONAL"})
    void perfilDisponibleParaTodosLosRolesHabilitados(String rol) {
        when(users.findByCorreoInstitucional("test@correounivalle.edu.co")).thenReturn(Optional.of(usuario(rol)));
        when(matriculas.findProgramasByEstudianteId(7)).thenReturn(List.of("Ingeniería"));
        var perfil=service.me(" TEST@CORREOUNIVALLE.EDU.CO ");
        assertThat(perfil.cedulaOCodigo()).isEqualTo("001234"); assertThat(perfil.cargo()).isEqualTo("TECNICO");
        assertThat(perfil.id()).isEqualTo(7); assertThat(perfil.rol()).isEqualTo(rol);
        assertThat(perfil.programa()).isEqualTo("Ingeniería");assertThat(perfil.sedeId()).isEqualTo(1);
    }
    @ParameterizedTest @ValueSource(strings={"CREADO","SUSPENDIDO","SIN_CONTRASENIA","DESCONOCIDO"})
    void noExponePerfilSiCuentaPierdeHabilitacion(String caso) {
        var user=usuario("ESTUDIANTE");
        switch(caso) {
            case "CREADO","SUSPENDIDO" -> user.setEstadoUsuario(EstadoUsuario.valueOf(caso));
            case "SIN_CONTRASENIA" -> user.setRequiereDefinirContrasenia(true);
            default -> user.setRol(Rol.builder().nombre("INVITADO").build());
        }
        when(users.findByCorreoInstitucional(anyString())).thenReturn(Optional.of(user));
        assertThatThrownBy(()->service.me("test@correounivalle.edu.co")).isInstanceOf(InvalidCredentialsException.class);
        verifyNoInteractions(matriculas);
    }
    @Test void cuentaInexistenteNoDevuelveDatos() {
        assertThatThrownBy(()->service.me("ausente@correounivalle.edu.co")).isInstanceOf(InvalidCredentialsException.class);
    }
}
