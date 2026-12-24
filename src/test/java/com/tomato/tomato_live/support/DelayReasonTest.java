package com.tomato.tomato_live.support;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class DelayReasonTest {

    @Test
    void explainsEachStage() {
        assertEquals(DelayReason.NONE, DelayReason.of("PLACED", false, false, false, 1));
        assertEquals(DelayReason.AWAITING_PAYMENT, DelayReason.of("PLACED", false, false, false, 6));
        assertEquals(DelayReason.SLOW_PREPARATION, DelayReason.of("ACCEPTED", true, false, false, 20));
        assertEquals(DelayReason.NO_RIDER_AVAILABLE, DelayReason.of("READY", true, false, false, 4));
        assertEquals(DelayReason.RIDER_OFFLINE, DelayReason.of("PICKED_UP", true, true, false, 1));
        assertEquals(DelayReason.NONE, DelayReason.of("DELIVERED", true, true, false, 99));
    }
}
