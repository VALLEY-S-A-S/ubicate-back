package com.valley.ubicate.push;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.auth.oauth2.ServiceAccountCredentials;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** Loads server credentials without persisting or logging inline secrets. */
final class FirebaseCredentialsLoader {
    private FirebaseCredentialsLoader() {}

    @FunctionalInterface
    interface DefaultCredentialsProvider {
        GoogleCredentials get() throws IOException;
    }

    static GoogleCredentials load(String project, String path, String json) throws IOException {
        return load(project, path, json, GoogleCredentials::getApplicationDefault);
    }

    static GoogleCredentials load(String project, String path, String json,
                                  DefaultCredentialsProvider defaults) throws IOException {
        if (!path.isBlank() && !json.isBlank()) {
            throw new IllegalArgumentException(
                    "Configura solo FIREBASE_CREDENTIALS_JSON o GOOGLE_APPLICATION_CREDENTIALS");
        }
        GoogleCredentials credentials;
        if (!json.isBlank()) {
            try (var input = new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8))) {
                credentials = ServiceAccountCredentials.fromStream(input);
            } catch (IOException | IllegalArgumentException error) {
                // Parsing exceptions may include input fragments. Never attach the secret as a cause.
                throw new IOException("FIREBASE_CREDENTIALS_JSON no contiene una cuenta de servicio válida");
            }
        } else if (!path.isBlank()) {
            try (var input = Files.newInputStream(Path.of(path))) {
                credentials = GoogleCredentials.fromStream(input);
            } catch (IOException | IllegalArgumentException error) {
                throw new IOException("No se pudo cargar GOOGLE_APPLICATION_CREDENTIALS");
            }
        } else {
            credentials = defaults.get();
        }
        if (credentials instanceof ServiceAccountCredentials account
                && !project.equals(account.getProjectId())) {
            throw new IllegalArgumentException(
                    "El proyecto de la cuenta de servicio no coincide con FIREBASE_PROJECT_ID");
        }
        return credentials;
    }
}
