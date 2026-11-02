package com.valley.ubicate.exception;

import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.FORBIDDEN)
public class CuentaNoVerificadaException extends RuntimeException {

    private final String code;

    public CuentaNoVerificadaException() {
        super("Cuenta pendiente de verificación");
        this.code = "ACCOUNT_NOT_VERIFIED";
    }

    public Map<String, Object> getBody() {
        return Map.of("message", getMessage(), "code", code);
    }

    public String getCode() {
        return code;
    }
}
