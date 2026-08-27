package com.silva.henrique.core_api.service;

import com.silva.henrique.core_api.web.dto.AuthOutput;

/** Carrega os tokens só até o controller transformá-los em cookie HttpOnly — nunca vão no corpo da resposta. */
public record AuthSession(String accessToken, String refreshToken, AuthOutput user) {
}
