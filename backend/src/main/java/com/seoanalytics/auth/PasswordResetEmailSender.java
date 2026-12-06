package com.seoanalytics.auth;

public interface PasswordResetEmailSender {
    void sendResetLink(String email, String resetLink);
    void sendVerificationCode(String email, String code);
}