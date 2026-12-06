package com.seoanalytics.auth;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

@Component
public class SmtpPasswordResetEmailSender implements PasswordResetEmailSender {
    private final JavaMailSender mailSender;
    private final String from;

    public SmtpPasswordResetEmailSender(JavaMailSender mailSender,
                                        @Value("${app.auth.email-from:no-reply@sitelens.local}") String from) {
        this.mailSender = mailSender;
        this.from = from;
    }

    @Override
    public void sendResetLink(String email, String resetLink) {
        send(email, "Reset your SiteLens password",
                "Use this link to reset your SiteLens password:\n\n" + resetLink);
    }

    @Override
    public void sendVerificationCode(String email, String code) {
        send(email, "Verify your SiteLens account",
                "Your SiteLens verification code is " + code + ". Enter it to verify your account.");
    }

    private void send(String recipient, String subject, String body) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(recipient);
        message.setSubject(subject);
        message.setText(body);
        mailSender.send(message);
    }
}