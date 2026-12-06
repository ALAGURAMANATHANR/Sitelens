package com.seoanalytics.repository;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;

/**
 * Opt-in smoke test for an explicitly provided Supabase test database.
 * It is disabled unless SUPABASE_TEST_DATABASE_URL is set.
 */
@EnabledIfEnvironmentVariable(named = "SUPABASE_TEST_DATABASE_URL", matches = "jdbc:postgresql://.+")
class SupabaseConnectionTest {

    @Test
    void connectsToSupabaseAndRunsAReadOnlyQuery() throws Exception {
        String username = System.getenv("SUPABASE_TEST_DATABASE_USERNAME");
        String password = System.getenv("SUPABASE_TEST_DATABASE_PASSWORD");
        if (username == null || username.isBlank() || password == null || password.isBlank()) {
            fail("Set SUPABASE_TEST_DATABASE_USERNAME and SUPABASE_TEST_DATABASE_PASSWORD for the Supabase smoke test.");
        }

        try (var connection = DriverManager.getConnection(
                     System.getenv("SUPABASE_TEST_DATABASE_URL"), username, password);
             Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery("SELECT 1")) {
            assertThat(result.next()).isTrue();
            assertThat(result.getInt(1)).isEqualTo(1);
        }
    }
}
