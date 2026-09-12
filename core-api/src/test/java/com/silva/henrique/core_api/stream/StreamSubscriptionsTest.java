package com.silva.henrique.core_api.stream;

import com.silva.henrique.core_api.messaging.BatchSoldOutConsumer;
import com.silva.henrique.core_api.messaging.OrderFailedConsumer;
import com.silva.henrique.core_api.messaging.OrderPaidConsumer;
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
    private BatchSoldOutConsumer batchSoldOutConsumer;

    @Mock
    private OrderPaidConsumer orderPaidConsumer;

    @Mock
    private OrderFailedConsumer orderFailedConsumer;

    @Test
    void subscribeAll_assinaOsTresStreams() {
        new StreamSubscriptions(subscriber, batchSoldOutConsumer, orderPaidConsumer, orderFailedConsumer).subscribeAll();

        verify(subscriber).subscribe(eq("stream:batch-sold-out"), eq("core-api-batch-rollover"), any());
        verify(subscriber).subscribe(eq("stream:order-paid"), eq("core-api-order-paid"), any());
        verify(subscriber).subscribe(eq("stream:order-failed"), eq("core-api-batch-reopen"), any());
    }
}
