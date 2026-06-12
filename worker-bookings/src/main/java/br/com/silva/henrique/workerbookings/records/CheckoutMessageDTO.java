package br.com.silva.henrique.workerbookings.records;

public record CheckoutMessageDTO(String eventId, String seatId, String userId, String credCardData) {
}
