package com.seoanalytics.auth;

import com.seoanalytics.exception.ApiException;

import java.util.regex.Pattern;

public final class StrongPasswordPolicy {
    public static final String VALIDATION_REGEX =
            "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[^A-Za-z0-9\\s]).+$";
    public static final String VALIDATION_MESSAGE =
            "Password must be 12-128 characters and include uppercase and lowercase letters, a number, and a special character.";
    private static final Pattern STRONG_PASSWORD = Pattern.compile(VALIDATION_REGEX);

    private StrongPasswordPolicy() {
    }

    public static boolean isStrong(String password) {
        return password != null && password.length() >= 12 && password.length() <= 128
                && STRONG_PASSWORD.matcher(password).matches();
    }

    public static void requireStrong(String password) {
        if (!isStrong(password)) {
            throw ApiException.invalid(VALIDATION_MESSAGE);
        }
    }
}
