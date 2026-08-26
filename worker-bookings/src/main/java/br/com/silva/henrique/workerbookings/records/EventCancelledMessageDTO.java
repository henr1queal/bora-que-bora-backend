package br.com.silva.henrique.workerbookings.records;

/** Espelha o payload publicado pelo core-api no tópico Kafka "event-cancelled". */
public record EventCancelledMessageDTO(String eventId) {
}
