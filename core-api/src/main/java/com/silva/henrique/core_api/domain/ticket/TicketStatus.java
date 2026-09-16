package com.silva.henrique.core_api.domain.ticket;

public enum TicketStatus {
    VALID,
    USED,
    CANCELLED,
    /** Titularidade transferida pra outra conta — o QR original nunca mais valida (ver supersededByTicketId). */
    TRANSFERRED
}
