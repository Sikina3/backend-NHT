package com.ansimue.nht.controller;

import com.ansimue.nht.service.AppConfigService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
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
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Relais OAuth 2.0 Google pour l'application mobile (Expo Go / build natif).
 *
 * Flux avec vérification par "polling" (fiable sur tous les navigateurs Android) :
 *   1. L'app génère un state aléatoire et ouvre /api/oauth/google/start?state=...
 *   2. Le backend redirige vers Google (client Web, response_type=code)
 *   3. Google rappelle /api/oauth/google/callback avec un code
 *   4. Le backend échange le code contre un id_token (client secret côté serveur),
 *      stocke le résultat en mémoire pour ce state et affiche une page "Connexion réussie"
 *   5. L'utilisateur revient dans l'app → l'app interroge /api/oauth/google/result?state=... et récupère l'id_token
 *   6. L'app envoie l'id_token à POST /api/users/google comme avant
 */
@RestController
@RequestMapping("/api/oauth/google")
@CrossOrigin(origins = "*")
public class GoogleOAuthController {

    private static final String GOOGLE_AUTH_URL = "https://accounts.google.com/o/oauth2/v2/auth";
    private static final String GOOGLE_TOKEN_URL = "https://oauth2.googleapis.com/token";
    private static final long STATE_TTL_MS = 10 * 60_000L;
    private static final long RESULT_TTL_MS = 5 * 60_000L;

    private final AppConfigService appConfig;
    private final String callbackUrl;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();
    private final Map<String, Long> pendingStates = new ConcurrentHashMap<>();
    private final Map<String, AuthResult> results = new ConcurrentHashMap<>();

    private record AuthResult(String status, String idToken, String error, long expiresAt) {
    }

    public GoogleOAuthController(
            AppConfigService appConfig,
            @Value("${app.backend.base-url:https://nht.blocsland.com}") String baseUrl) {
        this.appConfig = appConfig;
        this.callbackUrl = baseUrl.replaceAll("/+$", "") + "/api/oauth/google/callback";
    }

    @GetMapping("/start")
    public ResponseEntity<String> start(@RequestParam("state") String state) {
        if (state == null || state.isBlank() || state.length() > 128) {
            return htmlPage("Requête invalide", "Paramètre de session manquant ou invalide.");
        }
        cleanupExpired();
        String clientId = appConfig.get("GOOGLE_WEB_CLIENT_ID");
        String clientSecret = appConfig.get("GOOGLE_CLIENT_SECRET");
        if (clientId.isBlank() || clientSecret.isBlank()) {
            storeResult(state, new AuthResult("error", null, "server_not_configured",
                    System.currentTimeMillis() + RESULT_TTL_MS));
            return htmlPage("Connexion indisponible", "La connexion Google n’est pas encore configurée.");
        }
        pendingStates.put(state, System.currentTimeMillis() + STATE_TTL_MS);

        String url = GOOGLE_AUTH_URL
                + "?client_id=" + encode(clientId)
                + "&redirect_uri=" + encode(callbackUrl)
                + "&response_type=code"
                + "&scope=" + encode("openid email profile")
                + "&state=" + encode(state)
                + "&prompt=select_account";
        return ResponseEntity.status(302).location(URI.create(url)).build();
    }

    @GetMapping("/callback")
    public ResponseEntity<String> callback(
            @RequestParam(value = "code", required = false) String code,
            @RequestParam(value = "state", required = false) String state,
            @RequestParam(value = "error", required = false) String error) {
        Long expiresAt = state == null ? null : pendingStates.remove(state);
        if (state == null || expiresAt == null || expiresAt < System.currentTimeMillis()) {
            return htmlPage("Session expirée", "Veuillez relancer la connexion depuis l’application NHT.");
        }
        long resultExpiry = System.currentTimeMillis() + RESULT_TTL_MS;
        if (error != null) {
            storeResult(state, new AuthResult("error", null, "access_denied", resultExpiry));
            return htmlPage("Connexion annulée", "Vous pouvez revenir dans l’application NHT.");
        }
        if (code == null || code.isBlank()) {
            storeResult(state, new AuthResult("error", null, "auth_failed", resultExpiry));
            return htmlPage("Connexion échouée", "Vous pouvez revenir dans l’application NHT et réessayer.");
        }
        try {
            String idToken = exchangeCodeForIdToken(code);
            storeResult(state, new AuthResult("success", idToken, null, resultExpiry));
            return htmlPage("Connexion réussie", "Vous pouvez revenir dans l’application NHT.");
        } catch (Exception e) {
            System.err.println("Erreur échange OAuth Google: " + e.getMessage());
            storeResult(state, new AuthResult("error", null, "auth_failed", resultExpiry));
            return htmlPage("Connexion échouée", "Vous pouvez revenir dans l’application NHT et réessayer.");
        }
    }

    @GetMapping("/result")
    public ResponseEntity<Map<String, Object>> result(@RequestParam("state") String state) {
        cleanupExpired();
        AuthResult result = state == null ? null : results.remove(state);
        if (result != null) {
            if ("success".equals(result.status()) && result.idToken() != null) {
                return ResponseEntity.ok(Map.of("status", "success", "id_token", result.idToken()));
            }
            return ResponseEntity.ok(Map.of(
                    "status", "error",
                    "error", result.error() != null ? result.error() : "auth_failed"));
        }
        if (state != null && pendingStates.containsKey(state)) {
            return ResponseEntity.ok(Map.of("status", "pending"));
        }
        return ResponseEntity.ok(Map.of("status", "expired"));
    }

    private void storeResult(String state, AuthResult result) {
        results.put(state, result);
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

    private ResponseEntity<String> htmlPage(String title, String message) {
        String html = "<!doctype html><html lang=\"fr\"><head><meta charset=\"utf-8\">"
                + "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">"
                + "<title>" + title + " — NHT</title><style>"
                + "body{font-family:system-ui,-apple-system,'Segoe UI',sans-serif;background:#FAF7F2;"
                + "color:#292521;margin:0;min-height:100vh;display:flex;align-items:center;"
                + "justify-content:center;padding:24px;box-sizing:border-box;text-align:center}"
                + ".card{background:#fff;border-radius:24px;padding:32px 24px;max-width:360px;width:100%;"
                + "box-shadow:0 12px 32px rgba(26,52,71,.12)}"
                + "h1{font-size:22px;margin:0 0 10px;color:#1A3447}"
                + "p{font-size:15px;line-height:1.5;margin:0;color:#665B52}"
                + "</style></head><body><div class=\"card\"><h1>"
                + title + "</h1><p>" + message + "</p></div></body></html>";
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .contentType(MediaType.TEXT_HTML)
                .body(html);
    }

    private void cleanupExpired() {
        long now = System.currentTimeMillis();
        pendingStates.entrySet().removeIf(entry -> entry.getValue() < now);
        results.entrySet().removeIf(entry -> entry.getValue().expiresAt() < now);
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
