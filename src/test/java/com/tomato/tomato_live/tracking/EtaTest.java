package com.tomato.tomato_live.tracking;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class EtaTest {

    private final Eta.Point restaurant = new Eta.Point(17.385, 78.4867);
    private final Eta.Point customer = new Eta.Point(17.40, 78.50);

    @Test
    void shrinksAsTheRiderGetsCloser() {
        long far = Eta.seconds("PICKED_UP", restaurant, restaurant, customer, 0);
        long near = Eta.seconds("PICKED_UP", new Eta.Point(17.398, 78.498), restaurant, customer, 0);
        assertTrue(near < far);
    }

    @Test
    void isEmptyOnceDelivered() {
        assertNull(Eta.seconds("DELIVERED", restaurant, restaurant, customer, 0));
    }
}
