package com.silva.henrique.core_api.stream;

import com.silva.henrique.core_api.messaging.BatchSoldOutConsumer;
import com.silva.henrique.core_api.messaging.OrderPaidConsumer;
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
    private final BatchSoldOutConsumer batchSoldOutConsumer;
    private final OrderPaidConsumer orderPaidConsumer;

    public StreamSubscriptions(RedisStreamSubscriber subscriber, BatchSoldOutConsumer batchSoldOutConsumer,
                                OrderPaidConsumer orderPaidConsumer) {
        this.subscriber = subscriber;
        this.batchSoldOutConsumer = batchSoldOutConsumer;
        this.orderPaidConsumer = orderPaidConsumer;
    }

    @PostConstruct
    void subscribeAll() {
        subscriber.subscribe(BatchSoldOutConsumer.STREAM, BatchSoldOutConsumer.GROUP,
                batchSoldOutConsumer::onBatchSoldOut);
        subscriber.subscribe(OrderPaidConsumer.STREAM, OrderPaidConsumer.GROUP,
                orderPaidConsumer::onOrderPaid);
    }
}
