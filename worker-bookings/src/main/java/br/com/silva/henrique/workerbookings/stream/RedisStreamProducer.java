package br.com.silva.henrique.workerbookings.stream;

import org.springframework.data.redis.connection.stream.RecordId;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.util.Map;

/** Publica no Redis Stream — substitui o KafkaTemplate na migração da Fase 4. */
@Component
public class RedisStreamProducer {

    private final StringRedisTemplate redisTemplate;

    public RedisStreamProducer(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    public RecordId publish(String streamKey, String payloadJson) {
        return redisTemplate.opsForStream().add(streamKey, Map.of("payload", payloadJson));
    }
}
