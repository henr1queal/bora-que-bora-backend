package br.com.silva.henrique.workerbookings.stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.connection.stream.RecordId;
import org.springframework.data.redis.core.StreamOperations;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RedisStreamProducerTest {

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private StreamOperations<String, Object, Object> streamOperations;

    @Test
    void publish_mandaOPayloadNoCampoPayloadDoStream() {
        RecordId recordId = RecordId.of("1-1");
        when(redisTemplate.opsForStream()).thenReturn(streamOperations);
        when(streamOperations.add("stream:order-failed", Map.of("payload", "{\"a\":1}"))).thenReturn(recordId);

        RedisStreamProducer producer = new RedisStreamProducer(redisTemplate);
        RecordId result = producer.publish("stream:order-failed", "{\"a\":1}");

        assertThat(result).isEqualTo(recordId);
    }
}
