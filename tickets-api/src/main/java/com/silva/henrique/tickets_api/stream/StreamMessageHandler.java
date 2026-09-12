package com.silva.henrique.tickets_api.stream;

/** Lógica de negócio de um consumer de Redis Stream — recebe o JSON bruto, igual ao @KafkaListener antes. */
@FunctionalInterface
public interface StreamMessageHandler {
    void handle(String payloadJson);
}
