package com.valley.ubicate.security;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

//@esteban moreno
//clase de configuracion de spring security, aqui se declaran los beans
//que la autenticacion necesita: el codificador de contrasenias,
//el gestor de autenticacion y la cadena de filtros de seguridad
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private final CustomUserDetailsService userDetailsService;
    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final String allowedOrigins;

    //@esteban moreno
    //inyeccion de dependencias por constructor para usar la misma
    //instancia en toda la clase
    public SecurityConfig(CustomUserDetailsService userDetailsService,
                          JwtAuthenticationFilter jwtAuthenticationFilter,
                          @Value("${app.cors.allowed-origins:http://localhost:5173,http://127.0.0.1:5173}") String allowedOrigins) {
        this.userDetailsService = userDetailsService;
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
        this.allowedOrigins = allowedOrigins;
    }

    //@esteban moreno
    //bean que codifica y valida contrasenias con bcrypt, spring lo usa
    //para comparar la contrasenia enviada con el hash guardado en la bd
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    //@esteban moreno
    //bean authenticationmanager que orquesta la autenticacion, usa un
    //daoauthauthenticationprovider que delega la carga del usuario en
    //userdetailsservice y valida la contrasenia con passwordencoder,
    //se desactiva el ocultamiento de usernamenotfoundexception para poder
    //distinguir en el service si el correo no existe (solo en logs)
    @Bean
    public AuthenticationManager authenticationManager() {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider();
        provider.setUserDetailsService(userDetailsService);
        provider.setPasswordEncoder(passwordEncoder());
        provider.setHideUserNotFoundExceptions(false);
        return new ProviderManager(provider);
    }

    //@esteban moreno
    //bean que define la politica de cors permitiendo el origen del front
    //para que web y movil puedan consumir la api desde desarrollo
    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(Arrays.stream(allowedOrigins.split(","))
                .map(String::trim)
                .filter(origen -> !origen.isEmpty())
                .toList());
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "PATCH", "OPTIONS"));
        config.setAllowedHeaders(List.of("*"));
        config.setAllowCredentials(true);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }

    //@esteban moreno
    //bean securityfilterchain con las reglas http de seguridad: se desactiva
    //csrf por ser api sin estado, se permite el login y el health sin
    //autenticar y todo lo demas exige token, el filtro jwt corre antes del
    //filtro de autenticacion por usuario y contrasenia
    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers("/error").permitAll()
                        .requestMatchers("/api/admin/usuarios", "/api/admin/usuarios/**")
                        .hasAnyRole(RolesUsuario.ADMINISTRACION.toArray(String[]::new))
                        .requestMatchers(HttpMethod.POST, "/api/auth/activate", "/api/auth/activation-info").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/auth/bootstrap-status").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/auth/login", "/api/auth/register",
                                "/api/auth/resend-verification", "/api/auth/forgot-password",
                                "/api/auth/reset-password").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/auth/verify", "/api/health").permitAll()
                        //@lady vidal - el horario de asignaciones es exclusivo del panel web de administracion,
                        //debe ir antes del permitAll de /api/espacios/** para que no quede publico
                        .requestMatchers(HttpMethod.GET, "/api/espacios/horario", "/api/espacios/horario/**")
                        .hasAnyRole(RolesUsuario.ADMINISTRACION.toArray(String[]::new))

                        //horario general del periodo: lo consulta el móvil sin sesión y
                        //solo lectura; sigue protegido el endpoint administrativo de arriba
                        .requestMatchers(HttpMethod.GET, "/api/horarios/publicos").permitAll()

                        //@esteban moreno
                        //mis horarios: el estudiante y el docente solo leen lo suyo y
                        //la seleccion de grupos se guarda exclusivamente desde estudiantes
                        .requestMatchers(HttpMethod.GET, "/api/horarios/mios")
                        .hasAnyRole(RolesUsuario.HORARIOS_MIOS.toArray(String[]::new))
                        // HU-25: cambio puntual de salón exclusivo del docente
                        .requestMatchers(HttpMethod.GET, "/api/horarios/mios/proximas")
                        .hasRole("DOCENTE")
                        .requestMatchers(HttpMethod.POST,
                                "/api/horarios/mios/*/cambio-puntual",
                                "/api/horarios/mios/*/cambio-puntual/cancelacion",
                                "/api/horarios/mios/*/finalizar")
                        .hasRole("DOCENTE")
                        //@HU-25 - formulario externo de Sala de sistemas: lo usan
                        //los mismos roles que pueden reservar y los docentes
                        .requestMatchers(HttpMethod.POST, "/api/solicitudes/sala-sistemas")
                        .hasAnyRole(RolesUsuario.RESERVAS.toArray(String[]::new))
                        .requestMatchers(HttpMethod.PUT, "/api/horarios/seguimiento")
                        .hasAnyRole(RolesUsuario.HORARIOS_SEGUIMIENTO.toArray(String[]::new))

                        //consultar las franjas pendientes y guardar asignaciones es exclusivo del panel administrativo
                        .requestMatchers(HttpMethod.GET, "/api/franjas/pendientes")
                        .hasAnyRole(RolesUsuario.ADMINISTRACION.toArray(String[]::new))
                        //importar la carga academica de franjas (excel) es exclusivo del panel administrativo
                        .requestMatchers(HttpMethod.GET, "/api/franjas/plantilla")
                        .hasAnyRole(RolesUsuario.ADMINISTRACION.toArray(String[]::new))
                        .requestMatchers(HttpMethod.POST, "/api/franjas/importaciones")
                        .hasAnyRole(RolesUsuario.ADMINISTRACION.toArray(String[]::new))
                        .requestMatchers(HttpMethod.PUT, "/api/asignaciones")
                        .hasAnyRole(RolesUsuario.ADMINISTRACION.toArray(String[]::new))
                        .requestMatchers(HttpMethod.GET, "/api/asignaciones/candidatos")
                        .hasAnyRole(RolesUsuario.ADMINISTRACION.toArray(String[]::new))

                        .requestMatchers("/api/catalogo", "/api/catalogo/**")
                        .hasAnyRole(RolesUsuario.ADMINISTRACION.toArray(String[]::new))
                        .requestMatchers("/api/unidades", "/api/unidades/**",
                                "/api/espacios/*/unidades", "/api/espacios/*/unidades/**")
                        .hasAnyRole(RolesUsuario.ADMINISTRACION.toArray(String[]::new))
                        .requestMatchers(HttpMethod.GET, "/api/espacios/*/inventario")
                        .hasAnyRole(RolesUsuario.REPORTES_CREADORES.toArray(String[]::new))
                        .requestMatchers("/api/espacios/*/inventario", "/api/espacios/*/inventario/**")
                        .hasAnyRole(RolesUsuario.ADMINISTRACION.toArray(String[]::new))
                        .requestMatchers(HttpMethod.GET, "/api/espacios", "/api/espacios/**").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/espacios").hasAnyRole(RolesUsuario.ADMINISTRACION.toArray(String[]::new))
                        .requestMatchers(HttpMethod.PUT, "/api/espacios", "/api/espacios/**").hasAnyRole(RolesUsuario.ADMINISTRACION.toArray(String[]::new))
                        .requestMatchers(HttpMethod.PATCH, "/api/espacios", "/api/espacios/**").hasAnyRole(RolesUsuario.ADMINISTRACION.toArray(String[]::new))
                        .requestMatchers(HttpMethod.DELETE, "/api/espacios", "/api/espacios/**").hasAnyRole(RolesUsuario.ADMINISTRACION.toArray(String[]::new))
                        .requestMatchers(HttpMethod.GET, "/api/tipos-espacio", "/api/tipos-espacio/**").permitAll()
                        .requestMatchers("/api/bloques", "/api/bloques/**").hasAnyRole(RolesUsuario.ADMINISTRACION.toArray(String[]::new))
                        .requestMatchers(HttpMethod.GET, "/api/pisos", "/api/pisos/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/periodos-academicos/actual").permitAll()
                        .requestMatchers("/api/periodos-academicos", "/api/periodos-academicos/**")
                        .hasAnyRole(RolesUsuario.ADMINISTRACION.toArray(String[]::new))
                        // HU-33: reportes propios, atencion por sede y catalogo de anomalias.
                        .requestMatchers(HttpMethod.GET, "/api/tipos-anomalia", "/api/tipos-anomalia/**")
                        .hasAnyRole(RolesUsuario.REPORTES_CREADORES.toArray(String[]::new))
                        .requestMatchers(HttpMethod.POST, "/api/reportes")
                        .hasAnyRole(RolesUsuario.REPORTES_CREADORES.toArray(String[]::new))
                        .requestMatchers(HttpMethod.GET, "/api/reportes/mis-reportes")
                        .hasAnyRole(RolesUsuario.REPORTES_CREADORES.toArray(String[]::new))
                        .requestMatchers(HttpMethod.GET, "/api/reportes/pendientes")
                        .hasAnyRole(RolesUsuario.REPORTES_PENDIENTES.toArray(String[]::new))
                        .requestMatchers(HttpMethod.PATCH, "/api/reportes/*/completar", "/api/reportes/*/unidad")
                        .hasAnyRole(RolesUsuario.REPORTES_COMPLETAR.toArray(String[]::new))
                        .requestMatchers(HttpMethod.GET, "/api/reportes/*/evidencia", "/api/reportes/*/evidencias/*")
                        .hasAnyRole(RolesUsuario.REPORTES_LECTURA.toArray(String[]::new))
                        .requestMatchers(HttpMethod.GET, "/api/reportes", "/api/reportes/*")
                        .hasAnyRole(RolesUsuario.REPORTES_LECTURA.toArray(String[]::new))
                        .requestMatchers("/api/notificaciones/reservas", "/api/notificaciones/reservas/**")
                        .hasAnyRole(RolesUsuario.RESERVAS.toArray(String[]::new))
                        .requestMatchers("/api/notificaciones", "/api/notificaciones/**")
                        .hasAnyRole(RolesUsuario.REPORTES_ATENCION.toArray(String[]::new))
                        // @juan david - las reservas solo pueden ser creadas, consultadas o canceladas por usuarios institucionales con rol permitido
                        .requestMatchers("/api/reservas", "/api/reservas/**")
                        .hasAnyRole(RolesUsuario.RESERVAS.toArray(String[]::new))
                        // HU-09: auditoria y trazabilidad solo para administracion
                        .requestMatchers("/api/auditoria", "/api/auditoria/**")
                        .hasAnyRole(RolesUsuario.ADMINISTRACION.toArray(String[]::new))
                        // Historial de reservas y reportes: solo administracion.
                        .requestMatchers("/api/historial", "/api/historial/**")
                        .hasAnyRole(RolesUsuario.ADMINISTRACION.toArray(String[]::new))
                        .anyRequest().authenticated()
                )
                .exceptionHandling(handling -> handling
                        .authenticationEntryPoint((request, response, authException) -> {
                            response.setStatus(HttpStatus.UNAUTHORIZED.value());
                            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
                            response.getWriter().write(
                                    "{\"errors\":{\"auth\":\"No autenticado\"},\"message\":\"No autenticado\"}");
                        })
                        .accessDeniedHandler((request, response, accessDeniedException) -> {
                            response.setStatus(HttpStatus.FORBIDDEN.value());
                            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
                            response.getWriter().write(
                                    "{\"errors\":{\"auth\":\"No tienes permisos para realizar esta acción\"},\"message\":\"No tienes permisos para realizar esta acción\"}");
                        }))
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

}
