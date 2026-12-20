package com.ansimue.nht.dto;

public record AdminStoryDTO(
        Long id,
        String titre,
        String description,
        String photoCouverture,
        String categories,
        String statut,
        Integer prixCoins,
        Integer vues,
        Integer likes,
        Long auteurId,
        String auteurNom,
        int chapitresCount,
        int commentairesCount) {
}
