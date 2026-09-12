package com.silva.henrique.tickets_api.stream;

import com.silva.henrique.tickets_api.service.StockReleaseConsumer;
import jakarta.annotation.PostConstruct;
import org.springframework.stereotype.Component;

/**
 * Assina todos os streams que este serviço consome, injetando os consumers já como bean gerenciado
 * pelo Spring (proxy de AOP incluso) — ao contrário de cada consumer se auto-assinar via @PostConstruct,
 * que capturaria "this" antes do proxy existir e quebraria @Transactional silenciosamente.
 */
@Component
public class StreamSubscriptions {

    private final RedisStreamSubscriber subscriber;
    private final StockReleaseConsumer stockReleaseConsumer;

    public StreamSubscriptions(RedisStreamSubscriber subscriber, StockReleaseConsumer stockReleaseConsumer) {
        this.subscriber = subscriber;
        this.stockReleaseConsumer = stockReleaseConsumer;
    }

    @PostConstruct
    void subscribeAll() {
        subscriber.subscribe(StockReleaseConsumer.STREAM, StockReleaseConsumer.GROUP,
                stockReleaseConsumer::consumeMessage);
    }
}
