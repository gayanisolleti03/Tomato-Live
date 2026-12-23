package com.tomato.tomato_live.payment;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class WebhookSignatureTest {

    private final byte[] body = "{\"id\":\"evt_1\"}".getBytes();
    private final String header = "t=1000,v1=" + WebhookSignature.sign("secret", "1000", body);

    @Test
    void acceptsAFreshCorrectSignature() {
        assertTrue(WebhookSignature.isValid("secret", header, body, 1010));
    }

    @Test
    void rejectsForgedChangedOrOldRequests() {
        assertFalse(WebhookSignature.isValid("other", header, body, 1010));
        assertFalse(WebhookSignature.isValid("secret", header, "{}".getBytes(), 1010));
        assertFalse(WebhookSignature.isValid("secret", header, body, 2000));
        assertFalse(WebhookSignature.isValid("secret", null, body, 1010));
        assertFalse(WebhookSignature.isValid("", header, body, 1010));
    }
}
