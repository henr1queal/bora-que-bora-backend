package com.silva.henrique.core_api.ticket;

public record TicketPdfData(
        String code,
        String qrContent,
        String eventName,
        String eventDateTime,
        String eventLocation,
        String ticketTypeName,
        String holderName,
        int sequenceInOrder,
        int totalInOrder,
        String companyName,
        String companyDocument) {
}
