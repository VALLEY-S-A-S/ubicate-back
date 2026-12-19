package com.valley.ubicate.security;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import com.valley.ubicate.model.*;
import com.valley.ubicate.repository.UsuarioRepository;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.*;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

class JwtAuthenticationFilterTest {
    static final String SECRET = "clave-jwt-solo-pruebas-no-usar-en-produccion";
    UsuarioRepository users = mock(UsuarioRepository.class);
    JwtService jwt = new JwtService(SECRET,24);
    JwtAuthenticationFilter filter = new JwtAuthenticationFilter(jwt,users);
    Usuario user;
    @BeforeEach void fixture() {
        SecurityContextHolder.clearContext();
        user = Usuario.builder().id(1).nombre("Prueba").correoInstitucional("test@correounivalle.edu.co")
                .rol(Rol.builder().nombre("ADMIN").build()).contraseniaHash("hash")
                .estadoUsuario(EstadoUsuario.VERIFICADO).tokenVersion(0).build();
    }
    @AfterEach void cleanup() { SecurityContextHolder.clearContext(); }
    Authentication ejecutar(String token) throws Exception {
        var request = new MockHttpServletRequest("GET","/api/auth/me");
        if (token != null) request.addHeader("Authorization","Bearer "+token);
        var captured = new AtomicReference<Authentication>();
        filter.doFilter(request,new MockHttpServletResponse(),(req,res) -> captured.set(SecurityContextHolder.getContext().getAuthentication()));
        return captured.get();
    }
    @Test void autoridadesDeBdAunqueClaimConserveAdminYUnaSolaLectura() throws Exception {
        String token = jwt.generateToken(user); user.setRol(Rol.builder().nombre("TECNICO").build());
        when(users.findByCorreoInstitucional(user.getCorreoInstitucional())).thenReturn(Optional.of(user));
        var auth = ejecutar(token);
        assertThat(auth.getName()).isEqualTo(user.getCorreoInstitucional());
        assertThat(auth.getAuthorities()).extracting(Object::toString).containsExactly("ROLE_TECNICO");
        verify(users,times(1)).findByCorreoInstitucional(user.getCorreoInstitucional());
    }
    @Test void versionRevocadaNoAutentica() throws Exception {
        String token = jwt.generateToken(user); user.setTokenVersion(1);
        when(users.findByCorreoInstitucional(user.getCorreoInstitucional())).thenReturn(Optional.of(user));
        assertThat(ejecutar(token)).isNull();
    }
    @ParameterizedTest @ValueSource(strings={"CREADO","SUSPENDIDO","SIN_CONTRASENIA","ROL_DESCONOCIDO","INACTIVO"})
    void cuentaNoHabilitadaRechazadaAunqueJwtSeaValido(String caso) throws Exception {
        String token = jwt.generateToken(user);
        switch(caso) {
            case "CREADO","SUSPENDIDO" -> user.setEstadoUsuario(EstadoUsuario.valueOf(caso));
            case "SIN_CONTRASENIA" -> user.setRequiereDefinirContrasenia(true);
            case "INACTIVO" -> user.setActivo(false);
            default -> user.setRol(Rol.builder().nombre("INVITADO").build());
        }
        when(users.findByCorreoInstitucional(user.getCorreoInstitucional())).thenReturn(Optional.of(user));
        assertThat(ejecutar(token)).isNull();
    }
    @Test void versionAusenteNoSeAcepta() throws Exception {
        var token = Jwts.builder().subject(user.getCorreoInstitucional()).expiration(new Date(System.currentTimeMillis()+60000))
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8))).compact();
        when(users.findByCorreoInstitucional(user.getCorreoInstitucional())).thenReturn(Optional.of(user));
        assertThat(ejecutar(token)).isNull();
    }
    @Test void expiradoFirmaAjenaYMalformadoNoConsultanCuenta() throws Exception {
        assertThat(ejecutar(new JwtService(SECRET,-1).generateToken(user))).isNull();
        assertThat(ejecutar(new JwtService("otra-clave-jwt-de-pruebas-con-longitud-suficiente",24).generateToken(user))).isNull();
        assertThat(ejecutar("no-es-jwt")).isNull(); verifyNoInteractions(users);
    }
    @Test void sinTokenNoConsultaCuenta() throws Exception { assertThat(ejecutar(null)).isNull();verifyNoInteractions(users); }
    @Test void usuarioEliminadoNoAutentica() throws Exception { assertThat(ejecutar(jwt.generateToken(user))).isNull(); }
}
