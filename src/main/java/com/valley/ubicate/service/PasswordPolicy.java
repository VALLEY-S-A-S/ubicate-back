package com.valley.ubicate.service;
public final class PasswordPolicy {
    private PasswordPolicy() {}
    public static void validar(String password) {
        if (password == null || password.length() < 8
                || !password.chars().anyMatch(Character::isUpperCase)
                || !password.chars().anyMatch(Character::isDigit))
            throw new com.valley.ubicate.exception.PasswordValidationException("La contraseña debe tener mínimo 8 caracteres, una mayúscula y un número.");
    }
}
