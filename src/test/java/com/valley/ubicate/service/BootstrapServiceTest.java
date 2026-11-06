package com.valley.ubicate.service;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.valley.ubicate.dto.RegisterRequest;
import com.valley.ubicate.exception.BootstrapException;
import com.valley.ubicate.model.*;
import com.valley.ubicate.repository.*;
import com.valley.ubicate.validation.CorreoInstitucionalValidator;
import java.util.Optional;
import org.junit.jupiter.api.*;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

class BootstrapServiceTest {
    ConfiguracionInicialRepository configs;
    UsuarioRepository usuarios;
    RolRepository roles;
    SedeRepository sedes;
    BootstrapService service;
    ConfiguracionInicial config;
    final String clave = "clave-de-prueba-no-utilizar-en-produccion";
    @BeforeEach void preparar() {
        configs = mock(ConfiguracionInicialRepository.class);
        usuarios = mock(UsuarioRepository.class);
        roles = mock(RolRepository.class);
        sedes = mock(SedeRepository.class);
        config = ConfiguracionInicial.builder().id(1).build();
        service = servicio(clave);
    }
    BootstrapService servicio(String key) {
        return new BootstrapService(configs, usuarios, roles, sedes,
                new BCryptPasswordEncoder(), new CorreoInstitucionalValidator(), key, "Palmira");
    }
    RegisterRequest request() {
        return RegisterRequest.builder().nombre(" Admin ")
                .correoInstitucional("ADMIN@correounivalle.edu.co").contrasenia("Password1").build();
    }
    void abierto() { when(configs.findParaActualizar()).thenReturn(Optional.of(config)); }
    void error(String code, Runnable action) {
        assertThatThrownBy(action::run).isInstanceOfSatisfying(BootstrapException.class,
                e -> assertThat(e.getCode()).isEqualTo(code));
        verify(usuarios, never()).saveAndFlush(any());
    }
    @Test void creaAdminActivoConHashSinCorreoNiJwt() {
        abierto();
        when(roles.findByNombre("ADMIN")).thenReturn(Optional.of(Rol.builder().nombre("ADMIN").build()));
        when(sedes.findByNombre("Palmira")).thenReturn(Optional.of(Sede.builder().nombre("Palmira").build()));
        service.register(request(), clave);
        var captor = ArgumentCaptor.forClass(Usuario.class);
        verify(usuarios).saveAndFlush(captor.capture());
        Usuario u = captor.getValue();
        assertThat(u.getNombre()).isEqualTo("Admin");
        assertThat(u.getCorreoInstitucional()).isEqualTo("admin@correounivalle.edu.co");
        assertThat(new BCryptPasswordEncoder().matches("Password1", u.getContraseniaHash())).isTrue();
        assertThat(u.getRol().getNombre()).isEqualTo("ADMIN");
        assertThat(u.getSede().getNombre()).isEqualTo("Palmira");
        assertThat(u.getEstadoUsuario()).isEqualTo(EstadoUsuario.VERIFICADO);
        assertThat(u.isRequiereDefinirContrasenia()).isFalse();
        assertThat(u.getTokenVersion()).isZero();
        assertThat(u.getNotificacionesActivas()).isTrue();
    }
    @Test void cerradoTienePrioridadSobreClaveAusente() {
        abierto(); config.setCompletada(true);
        error("BOOTSTRAP_CLOSED", () -> servicio("").register(request(), null));
    }
    @Test void usuariosExistentesCierranAunqueMarcadorAbierto() {
        abierto(); when(usuarios.existsBy()).thenReturn(true);
        error("BOOTSTRAP_CLOSED", () -> service.register(request(), clave));
    }
    @Test void faltaClaveServidor() {
        abierto(); error("BOOTSTRAP_NOT_CONFIGURED", () -> servicio(" ").register(request(), clave));
    }
    @Test void claveIncorrectaOAusente() {
        abierto();
        error("BOOTSTRAP_INVALID_KEY", () -> service.register(request(), "otra"));
        error("BOOTSTRAP_INVALID_KEY", () -> service.register(request(), null));
    }
    @Test void faltaConfiguracion() {
        error("BOOTSTRAP_NOT_CONFIGURED", () -> service.register(request(), clave));
        error("BOOTSTRAP_NOT_CONFIGURED", () -> service.requiresSetup());
    }
    @Test void faltaRolOSede() {
        abierto(); error("BOOTSTRAP_NOT_CONFIGURED", () -> service.register(request(), clave));
        when(roles.findByNombre("ADMIN")).thenReturn(Optional.of(new Rol()));
        error("BOOTSTRAP_NOT_CONFIGURED", () -> service.register(request(), clave));
    }
    @Test void estadoSoloAbiertoSinUsuarios() {
        when(configs.findById(1)).thenReturn(Optional.of(config));
        assertThat(service.requiresSetup()).isTrue();
        when(usuarios.existsBy()).thenReturn(true);
        assertThat(service.requiresSetup()).isFalse();
        config.setCompletada(true);
        assertThat(service.requiresSetup()).isFalse();
    }
    @Test void validaCamposAntesDePersistir() {
        abierto();
        var r = request(); r.setNombre("x".repeat(151));
        assertThatIllegalArgumentException().isThrownBy(() -> service.register(r, clave));
        r.setNombre("Admin"); r.setContrasenia("debil");
        assertThatIllegalArgumentException().isThrownBy(() -> service.register(r, clave));
        r.setContrasenia("Password1"); r.setCorreoInstitucional("admin@example.com");
        assertThatThrownBy(() -> service.register(r, clave)).isInstanceOf(RuntimeException.class);
        verify(usuarios, never()).saveAndFlush(any());
    }
}
