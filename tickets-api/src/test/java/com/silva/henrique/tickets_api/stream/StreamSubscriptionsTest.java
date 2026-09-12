package com.silva.henrique.tickets_api.stream;

import com.silva.henrique.tickets_api.service.StockReleaseConsumer;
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
    private StockReleaseConsumer stockReleaseConsumer;

    @Test
    void subscribeAll_assinaOStreamDeOrderFailed() {
        new StreamSubscriptions(subscriber, stockReleaseConsumer).subscribeAll();

        verify(subscriber).subscribe(eq("stream:order-failed"), eq("stock-release-group-1"), any());
    }
}
