package com.valley.ubicate.push;

import static org.assertj.core.api.Assertions.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.auth.oauth2.AccessToken;
import com.google.auth.oauth2.GoogleCredentials;
import com.google.auth.oauth2.ServiceAccountCredentials;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPairGenerator;
import java.util.Base64;
import java.util.Map;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class FirebaseCredentialsLoaderTest {
    private static final String PROJECT = "test-project";
    private static String json;
    @TempDir Path directory;

    @BeforeAll static void generatedTestCredentials() throws Exception {
        var generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        var key = generator.generateKeyPair().getPrivate().getEncoded();
        String pem = "-----BEGIN PRIVATE KEY-----\n"
                + Base64.getMimeEncoder(64, new byte[]{'\n'}).encodeToString(key)
                + "\n-----END PRIVATE KEY-----\n";
        json = new ObjectMapper().writeValueAsString(Map.of(
                "type", "service_account", "project_id", PROJECT,
                "private_key_id", "generated-test-key", "private_key", pem,
                "client_email", "test@test-project.iam.gserviceaccount.com",
                "client_id", "1234", "token_uri", "https://oauth2.googleapis.com/token"));
    }

    private GoogleCredentials unexpectedDefault() {
        throw new AssertionError("Explicit credentials must not consult ADC");
    }

    @Test void loadsInlineServiceAccountWithoutWritingTheKey() throws Exception {
        var result = FirebaseCredentialsLoader.load(PROJECT, "", json, this::unexpectedDefault);
        assertThat(result).isInstanceOf(ServiceAccountCredentials.class);
        assertThat(((ServiceAccountCredentials) result).getProjectId()).isEqualTo(PROJECT);
    }

    @Test void preservesExplicitFileSupport() throws Exception {
        Path file = directory.resolve("credentials.json");
        Files.writeString(file, json, StandardCharsets.UTF_8);
        assertThat(FirebaseCredentialsLoader.load(PROJECT, file.toString(), "", this::unexpectedDefault))
                .isInstanceOf(ServiceAccountCredentials.class);
    }

    @Test void preservesDefaultCredentialsForLocalDevelopment() throws Exception {
        var expected = GoogleCredentials.create(new AccessToken("test-only", null));
        assertThat(FirebaseCredentialsLoader.load(PROJECT, "", "", () -> expected)).isSameAs(expected);
    }

    @Test void rejectsConflictingSourcesWithoutReadingEither() {
        assertThatThrownBy(() -> FirebaseCredentialsLoader.load(PROJECT, "missing.json", json, this::unexpectedDefault))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("solo FIREBASE_CREDENTIALS_JSON");
    }

    @Test void malformedInlineJsonDoesNotLeakSecretFragmentsOrCause() {
        IOException error = catchThrowableOfType(() -> FirebaseCredentialsLoader.load(
                PROJECT, "", "{\"private_key\":\"SENTINEL_DO_NOT_LOG", this::unexpectedDefault), IOException.class);
        assertThat(error).isNotNull().hasCause(null);
        var trace = new StringWriter();
        error.printStackTrace(new PrintWriter(trace));
        assertThat(trace.toString()).doesNotContain("SENTINEL_DO_NOT_LOG");
    }

    @Test void inlineJsonRequiresAServiceAccount() {
        assertThatThrownBy(() -> FirebaseCredentialsLoader.load(PROJECT, "",
                "{\"type\":\"authorized_user\",\"refresh_token\":\"test-only\"}", this::unexpectedDefault))
                .isInstanceOf(IOException.class).hasCause(null);
    }

    @Test void rejectsAnInlineKeyFromAnotherProject() {
        assertThatThrownBy(() -> FirebaseCredentialsLoader.load("another-project", "", json, this::unexpectedDefault))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("no coincide");
    }

    @Test void rejectsAFileFromAnotherProject() throws Exception {
        Path file = directory.resolve("credentials.json");
        Files.writeString(file, json);
        assertThatThrownBy(() -> FirebaseCredentialsLoader.load("another-project", file.toString(), "", this::unexpectedDefault))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("no coincide");
    }

    @Test void missingFileHasAnActionableError() {
        assertThatThrownBy(() -> FirebaseCredentialsLoader.load(PROJECT,
                directory.resolve("missing.json").toString(), "", this::unexpectedDefault))
                .isInstanceOf(IOException.class).hasMessage("No se pudo cargar GOOGLE_APPLICATION_CREDENTIALS")
                .hasCause(null);
    }
}
