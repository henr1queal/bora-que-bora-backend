package br.com.silva.henrique.workerbookings.records;

/** Payload que a Asaas envia em POST /webhooks/asaas — ver docs.asaas.com/docs/eventos-para-checkout. */
public record AsaasWebhookEventDTO(String id, String event, Checkout checkout) {

    public record Checkout(String id, String status) {
    }
}
