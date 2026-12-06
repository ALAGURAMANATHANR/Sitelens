package com.seoanalytics.auth;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StrongPasswordPolicyTest {
    @Test
    void acceptsPasswordContainingAllRequiredCharacterClasses() {
        assertThat(StrongPasswordPolicy.isStrong("Welcome@123!0")).isTrue();
    }

    @Test
    void rejectsPasswordsMissingAnyRequiredCharacterClassOrLength() {
        assertThat(StrongPasswordPolicy.isStrong("welcome@123!0")).isFalse();
        assertThat(StrongPasswordPolicy.isStrong("WELCOME@123!0")).isFalse();
        assertThat(StrongPasswordPolicy.isStrong("Welcome@abcdef!")).isFalse();
        assertThat(StrongPasswordPolicy.isStrong("Welcome123456")).isFalse();
        assertThat(StrongPasswordPolicy.isStrong("W@1a")).isFalse();
        assertThat(StrongPasswordPolicy.isStrong("A".repeat(127) + "a1!")).isFalse();
        assertThat(StrongPasswordPolicy.isStrong(null)).isFalse();
    }

    @Test
    void reportsClearValidationFailure() {
        assertThatThrownBy(() -> StrongPasswordPolicy.requireStrong("weak-password-123"))
                .hasMessage(StrongPasswordPolicy.VALIDATION_MESSAGE);
    }
}
