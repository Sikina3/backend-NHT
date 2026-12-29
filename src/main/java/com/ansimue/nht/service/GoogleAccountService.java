package com.ansimue.nht.service;

import com.ansimue.nht.entities.UserEntity;
import com.ansimue.nht.entities.WritterEntity;
import com.ansimue.nht.model.Role;
import com.ansimue.nht.repository.UserRepository;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdTokenVerifier;
import com.google.api.client.http.javanet.NetHttpTransport;
import com.google.api.client.json.gson.GsonFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.security.GeneralSecurityException;
import java.util.List;

@Service
public class GoogleAccountService {
    private final UserRepository users;
    private final AppConfigService appConfig;
    private volatile GoogleIdTokenVerifier verifier;
    private volatile String verifierClientId;

    public GoogleAccountService(UserRepository users, AppConfigService appConfig) {
        this.users = users;
        this.appConfig = appConfig;
    }

    private GoogleIdTokenVerifier currentVerifier() {
        String webClientId = appConfig.get("GOOGLE_WEB_CLIENT_ID");
        if (webClientId.isBlank()) {
            return null;
        }
        if (verifier == null || !webClientId.equals(verifierClientId)) {
            verifier = new GoogleIdTokenVerifier.Builder(new NetHttpTransport(), GsonFactory.getDefaultInstance())
                    .setAudience(List.of(webClientId))
                    .build();
            verifierClientId = webClientId;
        }
        return verifier;
    }

    public record Account(Long id, String nom, Role role, Integer soldeCoins, String photoProfile,
            String biographie, boolean googleAccount) {
        static Account from(UserEntity user) {
            String bio = user instanceof WritterEntity writer ? writer.getBiographie() : null;
            return new Account(user.getId(), user.getNom(), user.getRole(), user.getSoldeCoins(),
                    user.getPhotoProfile(), bio, true);
        }
    }

    public Account signIn(String credential, Role role) {
        GoogleIdToken.Payload identity = verify(credential);
        return users.findByGoogleSubject(identity.getSubject())
                .map(Account::from)
                .orElseGet(() -> createAccount(identity, role));
    }

    public GoogleIdToken.Payload verify(String credential) {
        if (credential == null || credential.isBlank() || credential.length() > 8192) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Jeton Google requis");
        }
        GoogleIdTokenVerifier activeVerifier = currentVerifier();
        if (activeVerifier == null) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Connexion Google non configurée");
        }

        GoogleIdToken token;
        try {
            token = activeVerifier.verify(credential);
        } catch (GeneralSecurityException | IOException | IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Jeton Google invalide");
        }

        if (token == null || !Boolean.TRUE.equals(token.getPayload().getEmailVerified())
                || token.getPayload().getSubject() == null || token.getPayload().getSubject().isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Compte Google non vérifié");
        }
        return token.getPayload();
    }

    private Account createAccount(GoogleIdToken.Payload identity, Role requestedRole) {
        Role role = requestedRole == Role.ecrivain ? Role.ecrivain : Role.lecteur;
        UserEntity user = role == Role.ecrivain ? new WritterEntity() : new UserEntity();
        user.setRole(role);
        user.setGoogleSubject(identity.getSubject());
        Object name = identity.get("name");
        user.setNom(name instanceof String displayName && !displayName.isBlank()
                ? displayName.substring(0, Math.min(255, displayName.length()))
                : "Lecteur NHT");
        if (identity.get("picture") instanceof String picture
                && picture.startsWith("https://lh3.googleusercontent.com/") && picture.length() <= 255) {
            user.setPhotoProfile(picture);
        }
        try {
            return Account.from(users.saveAndFlush(user));
        } catch (DataIntegrityViolationException error) {
            return users.findByGoogleSubject(identity.getSubject()).map(Account::from)
                    .orElseThrow(() -> error);
        }
    }
}
