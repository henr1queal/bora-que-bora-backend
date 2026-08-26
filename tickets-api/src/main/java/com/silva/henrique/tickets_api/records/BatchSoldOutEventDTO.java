package com.silva.henrique.tickets_api.records;

/** Payload publicado no tópico Kafka "batch-sold-out" quando o script Lua zera o estoque de um lote. */
public record BatchSoldOutEventDTO(String batchId, String ticketTypeId, String eventId) {
}
