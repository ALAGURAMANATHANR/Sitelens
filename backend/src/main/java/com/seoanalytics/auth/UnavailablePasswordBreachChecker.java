package com.seoanalytics.auth;

import org.springframework.stereotype.Component;

@Component
public class UnavailablePasswordBreachChecker implements PasswordBreachChecker {
    @Override
    public boolean isBreached(String password) {
        // TODO: connect a privacy-preserving breach-list checker when one is configured.
        return false;
    }
}