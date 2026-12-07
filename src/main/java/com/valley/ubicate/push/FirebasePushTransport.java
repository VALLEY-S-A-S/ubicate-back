package com.valley.ubicate.push;
import java.util.Map;
import com.google.firebase.*;
import com.google.firebase.messaging.*;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
@Component
@Profile("!test")
@ConditionalOnProperty(name="app.push.enabled",havingValue="true")
public class FirebasePushTransport implements PushTransport {
    private final FirebaseApp app;
    public FirebasePushTransport(@org.springframework.beans.factory.annotation.Value("${app.push.project-id:}") String project,
            @org.springframework.beans.factory.annotation.Value("${GOOGLE_APPLICATION_CREDENTIALS:}") String credentialsPath,
            @org.springframework.beans.factory.annotation.Value("${FIREBASE_CREDENTIALS_JSON:}") String credentialsJson) throws Exception {
        if(project.isBlank()) throw new IllegalStateException("FIREBASE_PROJECT_ID es obligatorio con push activado");
        var credentials=FirebaseCredentialsLoader.load(project,credentialsPath,credentialsJson);
        app=FirebaseApp.initializeApp(FirebaseOptions.builder().setCredentials(credentials).setProjectId(project).build(),"ubicate-push");
    }
    public void enviar(String token,Map<String,String> datos,long ttlSeconds) throws Exception {
        try { FirebaseMessaging.getInstance(app).send(Message.builder().setToken(token).putAllData(datos)
            .setAndroidConfig(AndroidConfig.builder().setPriority(AndroidConfig.Priority.HIGH).setTtl(ttlSeconds*1000).build()).build());
        } catch(FirebaseMessagingException error) {
            long delay=0;
            if(error.getHttpResponse()!=null) {
                for(var header:error.getHttpResponse().getHeaders().entrySet()) {
                    if(header.getKey().equalsIgnoreCase("Retry-After")) {
                        String value=String.valueOf(header.getValue()).replace("[", "").replace("]", "");
                        try { delay=Long.parseLong(value); } catch(NumberFormatException ignored) {
                            try { delay=java.time.Duration.between(java.time.Instant.now(),java.time.ZonedDateTime.parse(value,java.time.format.DateTimeFormatter.RFC_1123_DATE_TIME).toInstant()).getSeconds(); } catch(java.time.DateTimeException invalid) { delay=0; }
                        }
                    }
                }
            }
            throw new PushDeliveryException(error.getMessagingErrorCode()==null?"UNKNOWN":error.getMessagingErrorCode().name(),Math.max(0,delay));
        }
    }
    @jakarta.annotation.PreDestroy public void close() { app.delete(); }
}
