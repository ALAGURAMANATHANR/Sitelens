package com.seoanalytics.auth;

import org.junit.jupiter.api.Test;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class SmtpPasswordResetEmailSenderTest {
    @Test
    void sendsVerificationEmailThroughConfiguredMailSender() {
        JavaMailSender mailSender = mock(JavaMailSender.class);
        SmtpPasswordResetEmailSender sender = new SmtpPasswordResetEmailSender(mailSender, "noreply@example.com");

        sender.sendVerificationCode("user@example.com", "0042");

        var message = org.mockito.ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender).send(message.capture());
        assertThat(message.getValue().getFrom()).isEqualTo("noreply@example.com");
        assertThat(message.getValue().getTo()).containsExactly("user@example.com");
        assertThat(message.getValue().getText()).contains("0042");
    }

    @Test
    void sendsPasswordResetLinkThroughConfiguredMailSender() {
        JavaMailSender mailSender = mock(JavaMailSender.class);
        SmtpPasswordResetEmailSender sender = new SmtpPasswordResetEmailSender(mailSender, "noreply@example.com");

        sender.sendResetLink("user@example.com", "https://app.example/reset?token=redacted");

        verify(mailSender).send(any(SimpleMailMessage.class));
    }
}
