package com.valley.ubicate.security;

import java.io.IOException;
import java.util.Objects;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import com.valley.ubicate.model.Usuario;
import com.valley.ubicate.repository.UsuarioRepository;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

//@esteban moreno
//filtro que se ejecuta una sola vez por peticion, lee el token jwt del
//header authorization y si es valido deja el usuario autenticado en el
//contexto de seguridad para que el resto de la peticion sepa quien es
@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final CustomUserDetailsService userDetailsService;
    private final UsuarioRepository usuarioRepository;

    //@esteban moreno
    //inyeccion de dependencias por constructor
public JwtAuthenticationFilter(JwtService jwtService,
                               CustomUserDetailsService userDetailsService,
                               UsuarioRepository usuarioRepository) {
        this.jwtService = jwtService;
        this.userDetailsService = userDetailsService;
        this.usuarioRepository = usuarioRepository;
    }

    //@esteban moreno
    //extrae el token del header, lo valida y autentica al usuario, si el
    //token es invalido o el usuario esta deshabilitado sigue sin autenticar
    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain)
            throws ServletException, IOException {

        String header = request.getHeader("Authorization");

        if (header == null || !header.startsWith("Bearer ")) {
            filterChain.doFilter(request, response);
            return;
        }

        String token = header.substring(7);

        try {
            if (jwtService.isTokenValid(token)) {
                String username = jwtService.extractUsername(token);

                // Verificamos que la versión del token coincida con la de la BD
                if (username != null
                        && SecurityContextHolder.getContext().getAuthentication() == null) {

                    Integer tokenVersionFromClaims = jwtService.extractTokenVersion(token);
                    Usuario usuario = usuarioRepository.findByCorreoInstitucional(username)
                            .orElse(null);

                    if (usuario != null && Objects.equals(tokenVersionFromClaims, usuario.getTokenVersion())) {
                        UserDetails userDetails = userDetailsService.loadUserByUsername(username);

                        //@esteban moreno
                        //rechequeamos el estado del usuario para que un token de
                        //un usuario suspendido o sin verificar deje de dar acceso
                        if (userDetails.isEnabled()) {
                            UsernamePasswordAuthenticationToken authentication =
                                    new UsernamePasswordAuthenticationToken(
                                            userDetails,
                                            null,
                                            userDetails.getAuthorities()
                                    );
                            authentication.setDetails(
                                    new WebAuthenticationDetailsSource().buildDetails(request)
                            );
                            SecurityContextHolder.getContext().setAuthentication(authentication);
                        }
                    }
                    // Si la versión no coincide o usuario es null, no autenticamos -
                    // la cadena continuará y Spring responderá 401/403 según corresponda
                }
            }
        } catch (Exception e) {
            //@esteban moreno
            //token invalido o usuario inexistente, dejamos la peticion sin
            //autenticacion y el securityfilterchain respondera 401
            SecurityContextHolder.clearContext();
        }

        filterChain.doFilter(request, response);
    }

}
