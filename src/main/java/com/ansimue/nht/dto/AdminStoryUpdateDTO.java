package com.ansimue.nht.dto;

public record AdminStoryUpdateDTO(
        String titre,
        String description,
        String categories,
        String statut,
        Integer prixCoins) {
}
