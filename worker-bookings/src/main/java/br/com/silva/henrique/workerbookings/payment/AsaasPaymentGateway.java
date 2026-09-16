package br.com.silva.henrique.workerbookings.payment;

import br.com.silva.henrique.workerbookings.payment.asaas.AsaasCheckoutRequest;
import br.com.silva.henrique.workerbookings.payment.asaas.AsaasCheckoutResponse;
import br.com.silva.henrique.workerbookings.payment.asaas.AsaasPaymentListResponse;
import br.com.silva.henrique.workerbookings.payment.asaas.ViaCepClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.springframework.http.HttpStatus.BAD_GATEWAY;

@Component
@ConditionalOnProperty(name = "payment.gateway", havingValue = "asaas")
public class AsaasPaymentGateway implements PaymentGateway {

    private final RestClient restClient;
    private final ViaCepClient viaCepClient;
    private final int minutesToExpire;
    private final String successUrl;
    private final String cancelUrl;
    private final String expiredUrl;

    public AsaasPaymentGateway(@Value("${asaas.base-url}") String baseUrl,
                                @Value("${asaas.api-key}") String apiKey,
                                @Value("${asaas.checkout.minutes-to-expire}") int minutesToExpire,
                                @Value("${asaas.checkout.success-url}") String successUrl,
                                @Value("${asaas.checkout.cancel-url}") String cancelUrl,
                                @Value("${asaas.checkout.expired-url}") String expiredUrl,
                                ViaCepClient viaCepClient) {
        this.restClient = RestClient.builder()
                .baseUrl(baseUrl)
                .defaultHeader("access_token", apiKey)
                .build();
        this.viaCepClient = viaCepClient;
        this.minutesToExpire = minutesToExpire;
        this.successUrl = successUrl;
        this.cancelUrl = cancelUrl;
        this.expiredUrl = expiredUrl;
    }

    @Override
    public CheckoutSession createCheckout(UUID orderId, BigDecimal totalAmount, BigDecimal producerAmount,
                                           String producerWalletId, BuyerData buyer, String description) {
        AsaasCheckoutRequest request = new AsaasCheckoutRequest(
                List.of("PIX", "CREDIT_CARD"),
                List.of("DETACHED"),
                minutesToExpire,
                orderId.toString(),
                new AsaasCheckoutRequest.Callback(successUrl, cancelUrl, expiredUrl),
                List.of(new AsaasCheckoutRequest.Item("Ingresso", description, 1, totalAmount)),
                buildCustomerData(buyer),
                List.of(new AsaasCheckoutRequest.Split(producerWalletId, producerAmount)));

        try {
            AsaasCheckoutResponse response = restClient.post()
                    .uri("/v3/checkouts")
                    .body(request)
                    .retrieve()
                    .body(AsaasCheckoutResponse.class);
            return new CheckoutSession(response.id(), response.link());
        } catch (RestClientResponseException ex) {
            throw new ResponseStatusException(BAD_GATEWAY,
                    "Falha ao criar checkout na Asaas: " + ex.getResponseBodyAsString(), ex);
        }
    }

    /**
     * Sem buyer (teste de walletId iniciado pela produtora): não pré-preenche customerData, a
     * própria página hospedada da Asaas pede os dados do pagador — comportamento assumido, não
     * confirmado ao vivo em sandbox (ver ressalva da Fase K do plano); revisitar se a Asaas rejeitar
     * o checkout sem customerData.
     */
    private AsaasCheckoutRequest.CustomerData buildCustomerData(BuyerData buyer) {
        if (buyer == null) {
            return null;
        }
        return new AsaasCheckoutRequest.CustomerData(buyer.name(), buyer.cpfCnpj(), buyer.email(), buyer.phone(),
                buyer.address(), Integer.valueOf(buyer.addressNumber()), buyer.postalCode(), buyer.province(),
                viaCepClient.resolveIbgeCity(buyer.postalCode()));
    }

    @Override
    public PaymentResult refund(UUID orderId, String paymentReference, BigDecimal amount) {
        try {
            restClient.post().uri("/v3/payments/{id}/refund", paymentReference).retrieve().toBodilessEntity();
            return new PaymentResult(true, paymentReference, "ok");
        } catch (RestClientResponseException ex) {
            return new PaymentResult(false, paymentReference, ex.getResponseBodyAsString());
        }
    }

    /**
     * O Checkout Session da Asaas não é o Payment — o refund precisa do id do Payment, que só existe
     * depois que o checkout é efetivamente pago. Resolve via GET /v3/payments?checkoutSession={id}
     * (confirmado contra o sandbox real: retorna o payment associado àquele checkout).
     */
    @Override
    public String resolvePaymentId(String checkoutId) {
        try {
            AsaasPaymentListResponse response = restClient.get()
                    .uri("/v3/payments?checkoutSession={id}", checkoutId)
                    .retrieve()
                    .body(AsaasPaymentListResponse.class);
            if (response == null || response.data().isEmpty()) {
                throw new ResponseStatusException(BAD_GATEWAY,
                        "Nenhum payment encontrado na Asaas pro checkout " + checkoutId);
            }
            return response.data().get(0).id();
        } catch (RestClientResponseException ex) {
            throw new ResponseStatusException(BAD_GATEWAY,
                    "Falha ao resolver payment na Asaas: " + ex.getResponseBodyAsString(), ex);
        }
    }
}
