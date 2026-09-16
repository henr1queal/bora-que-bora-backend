package br.com.silva.henrique.workerbookings.stream;

import br.com.silva.henrique.workerbookings.service.BookingConsumer;
import br.com.silva.henrique.workerbookings.service.EventCancellationConsumer;
import br.com.silva.henrique.workerbookings.service.OrderRefundConsumer;
import br.com.silva.henrique.workerbookings.service.WalletVerificationRequestedConsumer;
import jakarta.annotation.PostConstruct;
import org.springframework.stereotype.Component;

/**
 * Assina todos os streams que este serviço consome, injetando os consumers já como bean gerenciado
 * pelo Spring (proxy de AOP incluso) — ao contrário de cada consumer se auto-assinar via @PostConstruct,
 * que capturaria "this" antes do proxy existir e quebraria @Transactional silenciosamente (é o caso do
 * BookingConsumer).
 */
@Component
public class StreamSubscriptions {

    private final RedisStreamSubscriber subscriber;
    private final BookingConsumer bookingConsumer;
    private final OrderRefundConsumer orderRefundConsumer;
    private final EventCancellationConsumer eventCancellationConsumer;
    private final WalletVerificationRequestedConsumer walletVerificationRequestedConsumer;

    public StreamSubscriptions(RedisStreamSubscriber subscriber, BookingConsumer bookingConsumer,
                                OrderRefundConsumer orderRefundConsumer,
                                EventCancellationConsumer eventCancellationConsumer,
                                WalletVerificationRequestedConsumer walletVerificationRequestedConsumer) {
        this.subscriber = subscriber;
        this.bookingConsumer = bookingConsumer;
        this.orderRefundConsumer = orderRefundConsumer;
        this.eventCancellationConsumer = eventCancellationConsumer;
        this.walletVerificationRequestedConsumer = walletVerificationRequestedConsumer;
    }

    @PostConstruct
    void subscribeAll() {
        subscriber.subscribe(BookingConsumer.STREAM, BookingConsumer.GROUP, bookingConsumer::consumeMessage);
        subscriber.subscribe(OrderRefundConsumer.STREAM, OrderRefundConsumer.GROUP,
                orderRefundConsumer::onOrderRefundRequested);
        subscriber.subscribe(EventCancellationConsumer.STREAM, EventCancellationConsumer.GROUP,
                eventCancellationConsumer::onEventCancelled);
        subscriber.subscribe(WalletVerificationRequestedConsumer.STREAM, WalletVerificationRequestedConsumer.GROUP,
                walletVerificationRequestedConsumer::onWalletVerificationRequested);
    }
}
