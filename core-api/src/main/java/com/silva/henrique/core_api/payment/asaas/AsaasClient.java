package com.silva.henrique.core_api.payment.asaas;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;

import static org.springframework.http.HttpStatus.BAD_GATEWAY;

@Component
public class AsaasClient {

    private final RestClient restClient;

    public AsaasClient(RestClient.Builder restClientBuilder,
                        @Value("${asaas.base-url}") String baseUrl,
                        @Value("${asaas.api-key}") String apiKey) {
        this.restClient = restClientBuilder
                .baseUrl(baseUrl)
                .defaultHeader("access_token", apiKey)
                .build();
    }

    public AsaasSubAccountResponse createSubAccount(AsaasSubAccountRequest request) {
        try {
            return restClient.post()
                    .uri("/v3/accounts")
                    .body(request)
                    .retrieve()
                    .body(AsaasSubAccountResponse.class);
        } catch (RestClientResponseException ex) {
            throw new ResponseStatusException(BAD_GATEWAY,
                    "Falha ao criar subconta na Asaas: " + ex.getResponseBodyAsString(), ex);
        }
    }
}
