package com.valley.ubicate.security;

import java.nio.charset.StandardCharsets;
import java.util.Date;

import javax.crypto.SecretKey;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.valley.ubicate.model.Usuario;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

//@esteban moreno
//servicio encargado de generar y validar los tokens jwt que se entregan
//tras el login, los clientes web y movil los envian en cada peticion
@Service
public class JwtService {

    //@esteban moreno
    //clave secreta con la que se firman los tokens, viene de la variable
    //de entorno jwt_secret y debe tener al menos 32 caracteres
    private final SecretKey key;

    //@esteban moreno
    //tiempo de vida del token en milisegundos, por defecto 24 horas
    private final long expirationMillis;

    //@esteban moreno
    //inyeccion de dependencias por constructor, la clave y las horas de
    //expiracion se leen desde application.properties
    public JwtService(@Value("${jwt.secret}") String secret,
                      @Value("${jwt.expiration-hours:24}") long expirationHours) {
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.expirationMillis = expirationHours * 60 * 60 * 1000;
    }

    //@esteban moreno
    //genera un token con los datos que el cliente necesita: el correo como
    //sujeto y los claims de id, nombre y rol para identificar al usuario
    public String generateToken(Usuario usuario) {
        Date now = new Date();
        Date expiry = new Date(now.getTime() + expirationMillis);

        return Jwts.builder()
                .subject(usuario.getCorreoInstitucional())
                .claim("id", usuario.getId())
                .claim("nombre", usuario.getNombre())
                .claim("tokenVersion", usuario.getTokenVersion())
                .claim("rol", usuario.getRol().getNombre())
                .issuedAt(now)
                .expiration(expiry)
                .signWith(key)
                .compact();
    }

    //@esteban moreno
    //extrae el correo (subject) de un token ya firmado
    public String extractUsername(String token) {
        return parseClaims(token).getSubject();
    }

    //@esteban moreno
    //valida que el token sea correcto y no haya expirado, devuelve false
    //ante cualquier error de firma o formato para no romper la peticion
    public boolean isTokenValid(String token) {
        try {
            parseClaims(token);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    //@esteban moreno
    //extrae la claim tokenVersion del token
    public Integer extractTokenVersion(String token) {
        return parseClaims(token).get("tokenVersion", Integer.class);
    }

    //@esteban moreno
    //parsea y verifica la firma del token, lanza excepcion si es invalido
    public java.time.Instant extractExpiration(String token) { return parseClaims(token).getExpiration().toInstant(); }

    private Claims parseClaims(String token) {
        return Jwts.parser()
                .verifyWith(key)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

}
