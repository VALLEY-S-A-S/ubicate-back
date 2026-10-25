package com.valley.ubicate.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

//@esteban moreno
//clase de configuracion de spring security, aqui se declaran los beans
//que la autenticacion necesita: el codificador de contrasenias,
//el gestor de autenticacion y la cadena de filtros de seguridad
@Configuration
@EnableWebSecurity
public class SecurityConfig {

   
    private final CustomUserDetailsService userDetailsService;

    //@esteban moreno
    //inyeccion de dependencias por constructor para usar la misma
    //instancia en toda la clase
    public SecurityConfig(CustomUserDetailsService userDetailsService) {
        this.userDetailsService = userDetailsService;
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
    //userdetailsservice y valida la contrasenia con passwordencoder
    @Bean
    public AuthenticationManager authenticationManager() {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider();
        provider.setUserDetailsService(userDetailsService);
        provider.setPasswordEncoder(passwordEncoder());
        return new ProviderManager(provider);
    }

    //@esteban moreno
    //bean securityfilterchain que define las reglas http de seguridad,
    //por ahora esta vacio y queda pendiente de configurar las rutas
    //publicas, protegidas y el manejo de csrf
    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        return http.build();
    }

}
