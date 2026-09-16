package br.com.silva.henrique.workerbookings.stream;

import br.com.silva.henrique.workerbookings.service.BookingConsumer;
import br.com.silva.henrique.workerbookings.service.EventCancellationConsumer;
import br.com.silva.henrique.workerbookings.service.OrderRefundConsumer;
import br.com.silva.henrique.workerbookings.service.WalletVerificationRequestedConsumer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class StreamSubscriptionsTest {

    @Mock
    private RedisStreamSubscriber subscriber;

    @Mock
    private BookingConsumer bookingConsumer;

    @Mock
    private OrderRefundConsumer orderRefundConsumer;

    @Mock
    private EventCancellationConsumer eventCancellationConsumer;

    @Mock
    private WalletVerificationRequestedConsumer walletVerificationRequestedConsumer;

    @Test
    void subscribeAll_assinaTodosOsStreams() {
        new StreamSubscriptions(subscriber, bookingConsumer, orderRefundConsumer, eventCancellationConsumer,
                walletVerificationRequestedConsumer)
                .subscribeAll();

        verify(subscriber).subscribe(eq("stream:tickets-checkout"), eq("booking-group-1"), any());
        verify(subscriber).subscribe(eq("stream:order-refund-requested"), eq("refund-group-1"), any());
        verify(subscriber).subscribe(eq("stream:event-cancelled"), eq("cancellation-group-1"), any());
        verify(subscriber).subscribe(eq("stream:wallet-verification-requested"), eq("wallet-verification-group-1"), any());
    }
}
