package com.ansimue.nht.dto;

public record AdminUserUpdateDTO(
        String nom,
        String ville,
        String biographie,
        Integer soldeCoins) {
}
