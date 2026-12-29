package com.ansimue.nht.util;

import java.util.ArrayList;
import java.util.List;

/**
 * Normalisation des numéros malgaches.
 * Forme canonique : +261XXXXXXXXX (sans 0 après l'indicatif).
 * Ex. : 034 29 438 02, +261 034 29 438 02 et 261342943802 -> +261342943802
 */
public final class PhoneUtils {

    private PhoneUtils() {
    }

    public static String clean(String phone) {
        return phone == null ? "" : phone.replaceAll("[\\s.\\-]+", "");
    }

    public static String canonicalize(String phone) {
        String clean = clean(phone);
        if (clean.isEmpty()) {
            return clean;
        }
        if (clean.startsWith("00")) {
            clean = "+" + clean.substring(2);
        }
        if (!clean.startsWith("+")) {
            clean = clean.startsWith("0") ? "+261" + clean.substring(1) : "+261" + clean;
        }
        // Supprime le 0 optionnel après l'indicatif : +2610XXXXXXXXX -> +261XXXXXXXXX
        if (clean.startsWith("+2610")) {
            clean = "+261" + clean.substring(5);
        }
        return clean;
    }

    /**
     * Toutes les variantes à essayer en base (pour retrouver les anciens comptes
     * enregistrés en +2610XXXXXXXXX).
     */
    public static List<String> candidates(String phone) {
        String cleaned = clean(phone);
        String canonical = canonicalize(phone);
        List<String> list = new ArrayList<>();
        if (!cleaned.isEmpty()) {
            list.add(cleaned);
        }
        if (!canonical.isEmpty() && !list.contains(canonical)) {
            list.add(canonical);
        }
        if (canonical.startsWith("+261") && canonical.length() > 4) {
            String legacy = "+2610" + canonical.substring(4);
            if (!list.contains(legacy)) {
                list.add(legacy);
            }
        }
        return list;
    }
}
