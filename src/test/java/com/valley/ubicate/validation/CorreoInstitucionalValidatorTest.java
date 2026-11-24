package com.valley.ubicate.validation;

import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

import com.valley.ubicate.exception.CorreoInstitucionalInvalidoException;

//@esteban
//prueba unica del validador de dominio: confirma que el correo institucional
//de ejemplo se acepta y que un correo de otro dominio lanza la excepcion
class CorreoInstitucionalValidatorTest {

    private final CorreoInstitucionalValidator validator = new CorreoInstitucionalValidator();

    @Test
    void validar_correoInstitucional_aceptaDominioUniversidadYRechazaOtroDominio() {
        assertThatNoException().isThrownBy(
                () -> validator.validar("esteban.roa@correounivalle.edu.co"));

        assertThatThrownBy(() -> validator.validar("em016822@gmail.com"))
                .isInstanceOf(CorreoInstitucionalInvalidoException.class);
    }

}
