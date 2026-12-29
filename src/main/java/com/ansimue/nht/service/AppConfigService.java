package com.ansimue.nht.service;

import com.ansimue.nht.entities.AppConfigEntity;
import com.ansimue.nht.repository.AppConfigRepository;
import org.springframework.stereotype.Service;

/**
 * Résout une clé de configuration :
 * 1. variable d'environnement du serveur (prioritaire),
 * 2. table MySQL app_config (clé = nom de la variable, valeur = la valeur).
 * La lecture se fait à chaque appel : une modification en base est prise en compte sans redémarrage.
 */
@Service
public class AppConfigService {

    private final AppConfigRepository repository;

    public AppConfigService(AppConfigRepository repository) {
        this.repository = repository;
    }

    public String get(String key) {
        String env = System.getenv(key);
        if (env != null && !env.isBlank()) {
            return env.trim();
        }
        try {
            return repository.findById(key)
                    .map(AppConfigEntity::getValeur)
                    .map(String::trim)
                    .filter(value -> !value.isBlank())
                    .orElse("");
        } catch (Exception e) {
            return "";
        }
    }
}
