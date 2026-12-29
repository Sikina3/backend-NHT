package com.ansimue.nht.controller;

import com.ansimue.nht.service.AppConfigService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Relais OAuth 2.0 Google pour les applications mobiles (Expo Go / build natif).
 *
 * Flux :
 *   1. L'app ouvre /api/oauth/google/start?returnTo=<deep-link-de-l-app>
 *   2. Le backend redirige vers Google (client Web, response_type=code)
 *   3. Google rappelle /api/oauth/google/callback avec un code
 *   4. Le backend échange le code contre un id_token (avec le client secret, côté serveur)
 *   5. Le backend redirige vers le deep link de l'app avec ?id_token=...
 *   6. L'app envoie l'id_token à POST /api/users/google comme avant
 */
@RestController
@RequestMapping("/api/oauth/google")
@CrossOrigin(origins = "*")
public class GoogleOAuthController {

    private static final String GOOGLE_AUTH_URL = "https://accounts.google.com/o/oauth2/v2/auth";
    private static final String GOOGLE_TOKEN_URL = "https://oauth2.googleapis.com/token";
    private static final long STATE_TTL_MS = 10 * 60_000L;

    private final AppConfigService appConfig;
    private final String callbackUrl;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();
    private final Map<String, PendingState> pendingStates = new ConcurrentHashMap<>();

    private record PendingState(String returnTo, long expiresAt) {
    }

    public GoogleOAuthController(
            AppConfigService appConfig,
            @Value("${app.backend.base-url:https://nht.blocsland.com}") String baseUrl) {
        this.appConfig = appConfig;
        this.callbackUrl = baseUrl.replaceAll("/+$", "") + "/api/oauth/google/callback";
    }

    @GetMapping("/start")
    public ResponseEntity<Void> start(@RequestParam("returnTo") String returnTo) {
        if (!isAllowedReturnTo(returnTo)) {
            return ResponseEntity.badRequest().build();
        }
        String clientId = appConfig.get("GOOGLE_WEB_CLIENT_ID");
        String clientSecret = appConfig.get("GOOGLE_CLIENT_SECRET");
        if (clientId.isBlank() || clientSecret.isBlank()) {
            return redirect(returnTo, "error", "server_not_configured");
        }

        cleanupExpiredStates();
        String state = UUID.randomUUID().toString();
        pendingStates.put(state, new PendingState(returnTo, System.currentTimeMillis() + STATE_TTL_MS));

        String url = GOOGLE_AUTH_URL
                + "?client_id=" + encode(clientId)
                + "&redirect_uri=" + encode(callbackUrl)
                + "&response_type=code"
                + "&scope=" + encode("openid email profile")
                + "&state=" + encode(state)
                + "&prompt=select_account";
        return redirectTo(url);
    }

    @GetMapping("/callback")
    public ResponseEntity<Void> callback(
            @RequestParam(value = "code", required = false) String code,
            @RequestParam(value = "state", required = false) String state,
            @RequestParam(value = "error", required = false) String error) {
        PendingState pending = state == null ? null : pendingStates.remove(state);
        if (pending == null || pending.expiresAt() < System.currentTimeMillis()) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).build();
        }
        if (error != null) {
            return redirect(pending.returnTo(), "error", "access_denied");
        }
        if (code == null || code.isBlank()) {
            return redirect(pending.returnTo(), "error", "auth_failed");
        }
        try {
            String idToken = exchangeCodeForIdToken(code);
            return redirect(pending.returnTo(), "id_token", idToken);
        } catch (Exception e) {
            System.err.println("Erreur échange OAuth Google: " + e.getMessage());
            return redirect(pending.returnTo(), "error", "auth_failed");
        }
    }

    private String exchangeCodeForIdToken(String code) throws Exception {
        String clientId = appConfig.get("GOOGLE_WEB_CLIENT_ID");
        String clientSecret = appConfig.get("GOOGLE_CLIENT_SECRET");
        if (clientId.isBlank() || clientSecret.isBlank()) {
            throw new IllegalStateException("Configuration Google OAuth absente");
        }
        String form = "code=" + encode(code)
                + "&client_id=" + encode(clientId)
                + "&client_secret=" + encode(clientSecret)
                + "&redirect_uri=" + encode(callbackUrl)
                + "&grant_type=authorization_code";
        HttpRequest request = HttpRequest.newBuilder(URI.create(GOOGLE_TOKEN_URL))
                .timeout(Duration.ofSeconds(15))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form))
                .build();
        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) {
            throw new IllegalStateException("Endpoint token Google: HTTP " + response.statusCode());
        }
        JsonNode json = objectMapper.readTree(response.body());
        String idToken = json.path("id_token").asText(null);
        if (idToken == null || idToken.isBlank()) {
            throw new IllegalStateException("id_token absent de la réponse Google");
        }
        return idToken;
    }

    private boolean isAllowedReturnTo(String returnTo) {
        if (returnTo == null || returnTo.isBlank()) {
            return false;
        }
        String lower = returnTo.toLowerCase(Locale.ROOT);
        return lower.startsWith("frontnht://")
                || lower.startsWith("exp://")
                || lower.startsWith("http://localhost")
                || lower.startsWith("https://localhost");
    }

    private ResponseEntity<Void> redirect(String base, String key, String value) {
        String separator = base.contains("?") ? "&" : "?";
        String target = base + separator + key + "=" + encode(value);
        return redirectTo(target);
    }

    private ResponseEntity<Void> redirectTo(String url) {
        return ResponseEntity.status(HttpStatus.FOUND).location(URI.create(url)).build();
    }

    private void cleanupExpiredStates() {
        long now = System.currentTimeMillis();
        pendingStates.entrySet().removeIf(entry -> entry.getValue().expiresAt() < now);
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
