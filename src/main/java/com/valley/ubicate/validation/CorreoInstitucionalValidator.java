package com.valley.ubicate.validation;

import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

import com.valley.ubicate.exception.CorreoInstitucionalInvalidoException;

//@esteban
//validador reutilizable del dominio institucional, lo usan los services que
//reciban un correo (login, logout y el futuro registro) para no duplicar la regla
@Component
public class CorreoInstitucionalValidator {

    //@esteban
    //solo acepta correos que terminen exactamente en el dominio de la
    //universidad, rechaza subdominios y sufijos agregados, sin importar mayusculas
    private static final Pattern DOMINIO_UNIVERSIDAD =
            Pattern.compile("^[^@\\s]+@correounivalle\\.edu\\.co$", Pattern.CASE_INSENSITIVE);

    //@esteban
    //normaliza el correo y lanza la excepcion de dominio cuando no cumple
    public void validar(String correo) {
        if (correo == null || !DOMINIO_UNIVERSIDAD.matcher(correo.trim()).matches()) {
            throw new CorreoInstitucionalInvalidoException();
        }
    }

}
