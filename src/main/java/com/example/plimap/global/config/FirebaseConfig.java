package com.example.plimap.global.config;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.messaging.FirebaseMessaging;
import java.io.IOException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConditionalOnProperty(prefix = "plimap.fcm", name = "enabled", havingValue = "true")
public class FirebaseConfig {

    @Bean
    public FirebaseApp firebaseApp(@Value("${plimap.fcm.project-id}") String projectId) {
        if (projectId.isBlank()) {
            throw new IllegalStateException("FCM is enabled but plimap.fcm.project-id is blank");
        }
        synchronized (FirebaseApp.class) {
            return getOrInitialize(projectId);
        }
    }

    private FirebaseApp getOrInitialize(String projectId) {
        var existing = FirebaseApp.getApps().stream()
                    .filter(app -> FirebaseApp.DEFAULT_APP_NAME.equals(app.getName()))
                    .findFirst();
        if (existing.isPresent()) {
            FirebaseApp app = existing.get();
            if (!projectId.equals(app.getOptions().getProjectId())) {
                throw new IllegalStateException("Existing FirebaseApp project does not match FCM configuration");
            }
            return app;
        }
        try {
            FirebaseOptions options = FirebaseOptions.builder()
                    .setCredentials(GoogleCredentials.getApplicationDefault())
                    .setProjectId(projectId)
                    .build();
            return FirebaseApp.initializeApp(options);
        } catch (IOException e) {
            throw new IllegalStateException("FCM ADC lookup failed for project " + projectId
                    + " (" + e.getClass().getSimpleName() + ")");
        } catch (RuntimeException e) {
            throw new IllegalStateException("FCM initialization failed for project " + projectId
                    + "; verify Firebase project configuration (" + e.getClass().getSimpleName() + ")");
        }
    }

    @Bean
    public FirebaseMessaging firebaseMessaging(FirebaseApp firebaseApp) {
        return FirebaseMessaging.getInstance(firebaseApp);
    }
}
