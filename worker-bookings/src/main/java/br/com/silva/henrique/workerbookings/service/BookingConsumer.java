package br.com.silva.henrique.workerbookings.service;

import br.com.silva.henrique.workerbookings.records.CheckoutMessageDTO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

@Service
public class BookingConsumer {

    @Autowired
    private ObjectMapper objectMapper;

    @KafkaListener(topics = "tickets-checkout", groupId = "booking-group-1")
    public void consumeMessage(String jsonMessage) {
        try {
            CheckoutMessageDTO order = objectMapper.readValue(jsonMessage, CheckoutMessageDTO.class);

            System.out.println("WORKER RECEBEU O PEDIDO DA FILA!");
            System.out.println("Evento: " + order.eventId());
            System.out.println("Assento: " + order.seatId());
            System.out.println("Usuário: " + order.userId());
            System.out.println("Simulando cobrança no cartão " + order.credCardData() + "...");
        } catch (Exception e) {
            System.err.println("Error on convert Kafka message: " + e.getMessage());
        }
    }
}
