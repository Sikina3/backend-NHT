package com.ansimue.nht.dto;

public record AdminUserDTO(
        Long id,
        String nom,
        String numTel,
        String ville,
        String role,
        Integer soldeCoins,
        String photoProfile,
        String biographie,
        boolean googleAccount,
        int storiesCount,
        long totalReads,
        int followers,
        int following) {
}
