package com.ansimue.nht.dto;

public record AdminStatsDTO(
        long users,
        long writers,
        long readers,
        long admins,
        long stories,
        long chapters,
        long comments,
        long views,
        long likes) {
}
