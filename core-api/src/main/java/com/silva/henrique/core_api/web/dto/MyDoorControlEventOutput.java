package com.silva.henrique.core_api.web.dto;

import java.time.Instant;
import java.util.UUID;

public record MyDoorControlEventOutput(UUID eventId, String eventName, String companyName, Instant startsAt) {
}
