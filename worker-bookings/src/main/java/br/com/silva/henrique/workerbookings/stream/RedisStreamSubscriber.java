package br.com.silva.henrique.workerbookings.stream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.connection.stream.Consumer;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.connection.stream.ReadOffset;
import org.springframework.data.redis.connection.stream.StreamOffset;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.stream.StreamMessageListenerContainer;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Assina um Redis Stream com semântica de consumer group (equivalente ao @KafkaListener):
 * cada mensagem só é entregue a uma instância do grupo, ack manual só depois do handler terminar sem
 * erro (se der erro, a mensagem fica pendente no PEL e pode ser reprocessada — at-least-once, igual
 * ao Kafka hoje).
 */
@Component
public class RedisStreamSubscriber {

    private static final Logger log = LoggerFactory.getLogger(RedisStreamSubscriber.class);

    private final StreamMessageListenerContainer<String, MapRecord<String, String, String>> container;
    private final StringRedisTemplate redisTemplate;

    public RedisStreamSubscriber(StreamMessageListenerContainer<String, MapRecord<String, String, String>> container,
                                  StringRedisTemplate redisTemplate) {
        this.container = container;
        this.redisTemplate = redisTemplate;
    }

    public void subscribe(String streamKey, String group, StreamMessageHandler handler) {
        ensureGroupExists(streamKey, group);
        String consumerName = UUID.randomUUID().toString();

        container.receive(
                Consumer.from(group, consumerName),
                StreamOffset.create(streamKey, ReadOffset.lastConsumed()),
                message -> {
                    try {
                        handler.handle(message.getValue().get("payload"));
                        redisTemplate.opsForStream().acknowledge(streamKey, group, message.getId());
                    } catch (RuntimeException e) {
                        log.error("Falha ao processar mensagem {} do stream {} (grupo {}) — não confirmada, "
                                + "será reprocessada.", message.getId(), streamKey, group, e);
                    }
                });

        log.info("Assinado no stream {} (grupo {}, consumer {}).", streamKey, group, consumerName);
    }

    private void ensureGroupExists(String streamKey, String group) {
        try {
            redisTemplate.opsForStream().createGroup(streamKey, ReadOffset.from("0"), group);
        } catch (RuntimeException e) {
            if (isBusyGroup(e)) {
                log.debug("Grupo {} já existe no stream {} — ok.", group, streamKey);
            } else {
                throw e;
            }
        }
    }

    /** BUSYGROUP (grupo já existe) vem numa causa aninhada (RedisSystemException -> RedisBusyException), não na mensagem externa. */
    private boolean isBusyGroup(Throwable e) {
        for (Throwable current = e; current != null; current = current.getCause()) {
            if (current.getMessage() != null && current.getMessage().contains("BUSYGROUP")) {
                return true;
            }
        }
        return false;
    }
}
