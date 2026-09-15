package com.silva.henrique.core_api.domain.event;

/** Classificação indicativa do evento (Ministério da Justiça) — informativa, o sistema nunca barra ninguém na compra. */
public enum AgeRating {
    FREE("Livre"),
    TEN("10 anos"),
    TWELVE("12 anos"),
    FOURTEEN("14 anos"),
    SIXTEEN("16 anos"),
    EIGHTEEN("18 anos");

    private final String label;

    AgeRating(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
