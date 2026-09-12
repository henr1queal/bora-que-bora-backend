package br.com.silva.henrique.workerbookings.service;

import br.com.silva.henrique.workerbookings.stream.RedisStreamProducer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.databind.ObjectMapper;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class OrderFailedProducerTest {

    @Mock
    private RedisStreamProducer streamProducer;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void publish_mandaOrderIdBatchIdEQuantityNoStreamCerto() {
        OrderFailedProducer producer = new OrderFailedProducer(streamProducer, objectMapper);
        UUID orderId = UUID.randomUUID();
        UUID batchId = UUID.randomUUID();

        producer.publish(orderId, batchId, 3);

        ArgumentCaptor<String> payloadCaptor = ArgumentCaptor.forClass(String.class);
        verify(streamProducer).publish(org.mockito.ArgumentMatchers.eq("stream:order-failed"), payloadCaptor.capture());

        @SuppressWarnings("unchecked")
        Map<String, Object> payload = objectMapper.readValue(payloadCaptor.getValue(), Map.class);
        assertThat(payload).containsEntry("orderId", orderId.toString());
        assertThat(payload).containsEntry("batchId", batchId.toString());
        assertThat(payload).containsEntry("quantity", 3);
    }
}
