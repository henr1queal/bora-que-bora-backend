package com.silva.henrique.core_api.messaging;

/** Payload publicado pelo tickets-api no tópico "batch-sold-out" quando o script Lua zera o estoque. */
public record BatchSoldOutMessage(String batchId, String ticketTypeId, String eventId) {
}
