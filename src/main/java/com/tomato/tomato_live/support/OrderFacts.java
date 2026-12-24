package com.tomato.tomato_live.support;

import java.math.BigDecimal;
import java.util.UUID;

/** Everything the assistant is allowed to know about one order, read from the database. */
record OrderFacts(UUID orderId, String status, BigDecimal total, boolean paid, long minutesSinceOrdered,
        long minutesInCurrentStatus, boolean riderAssigned, boolean riderOnline, Long etaMinutes,
        DelayReason delayReason, String delayExplanation) {
}
