package com.ansimue.nht.dto;

import java.time.LocalDateTime;

public record AdminCommentDTO(
        Long id,
        String contenu,
        LocalDateTime dateCommentaire,
        Long userId,
        String userNom,
        String userPhoto,
        Long storyId,
        String storyTitre,
        Long auteurId,
        String auteurNom) {
}
