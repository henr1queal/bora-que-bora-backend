package com.silva.henrique.core_api.service;

import com.silva.henrique.core_api.stream.RedisStreamProducer;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import java.util.Map;
import java.util.UUID;

/** worker-bookings consome pra criar o checkout de teste de verdade na Asaas. */
@Service
public class WalletVerificationRequestedProducer {

    private static final String STREAM = "stream:wallet-verification-requested";

    private final RedisStreamProducer streamProducer;
    private final ObjectMapper objectMapper;

    public WalletVerificationRequestedProducer(RedisStreamProducer streamProducer, ObjectMapper objectMapper) {
        this.streamProducer = streamProducer;
        this.objectMapper = objectMapper;
    }

    public void publish(UUID walletVerificationId) {
        String payloadJson = objectMapper.writeValueAsString(
                Map.of("walletVerificationId", walletVerificationId.toString()));
        streamProducer.publish(STREAM, payloadJson);
    }
}
