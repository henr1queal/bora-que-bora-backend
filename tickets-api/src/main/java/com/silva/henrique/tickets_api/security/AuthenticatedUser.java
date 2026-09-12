package com.silva.henrique.tickets_api.security;

import java.util.UUID;

/** Principal autenticado — extraído do JWT emitido pelo core-api, nunca do corpo da requisição. */
public record AuthenticatedUser(UUID userId) {
}
