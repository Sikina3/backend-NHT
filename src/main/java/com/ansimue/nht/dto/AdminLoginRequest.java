package com.ansimue.nht.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public record AdminLoginRequest(
        @JsonProperty("num_tel") String numTel,
        @JsonProperty("mot_de_passe") String motDePasse) {
}
