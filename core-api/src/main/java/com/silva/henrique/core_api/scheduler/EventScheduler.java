package com.silva.henrique.core_api.scheduler;

import com.silva.henrique.core_api.domain.event.Event;
import com.silva.henrique.core_api.service.EventService;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;

/**
 * Processo único numa VPS — @Scheduled simples é suficiente, sem Quartz/ShedLock. Só encerra
 * eventos que a própria produtora configurou com endsAt — encerramento manual continua por
 * EventController#end, acionado a qualquer momento independente deste job.
 */
@Component
public class EventScheduler {

    private final EventService eventService;

    public EventScheduler(EventService eventService) {
        this.eventService = eventService;
    }

    @Scheduled(fixedDelayString = "${batch.scheduler.fixed-delay-ms}")
    public void endEventsPastEndsAt() {
        for (Event event : eventService.findEndableEvents(Instant.now())) {
            eventService.endAutomatically(event.getId());
        }
    }
}
