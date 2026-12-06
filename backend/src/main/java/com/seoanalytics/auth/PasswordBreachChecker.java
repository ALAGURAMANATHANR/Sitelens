package com.seoanalytics.auth;

public interface PasswordBreachChecker {
    boolean isBreached(String password);
}