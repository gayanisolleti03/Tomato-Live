package com.tomato.tomato_live.order;

import static com.tomato.tomato_live.order.OrderStatus.*;
import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

import com.tomato.tomato_live.auth.Role;

class OrderRulesTest {

    @Test
    void followsTheHappyPath() {
        assertTrue(PLACED.canMoveTo(ACCEPTED));
        assertTrue(ACCEPTED.canMoveTo(READY));
        assertTrue(READY.canMoveTo(PICKED_UP));
        assertTrue(PICKED_UP.canMoveTo(DELIVERED));
    }

    @Test
    void rejectsSkippingAndGoingBack() {
        assertFalse(PLACED.canMoveTo(READY));
        assertFalse(READY.canMoveTo(ACCEPTED));
        assertFalse(PICKED_UP.canMoveTo(CANCELLED));
        for (OrderStatus next : OrderStatus.values()) {
            assertFalse(DELIVERED.canMoveTo(next));
            assertFalse(CANCELLED.canMoveTo(next));
        }
    }

    @Test
    void limitsMovesByRole() {
        assertTrue(OrderRules.roleMay(Role.CUSTOMER, PLACED, CANCELLED));
        assertFalse(OrderRules.roleMay(Role.CUSTOMER, ACCEPTED, CANCELLED));
        assertFalse(OrderRules.roleMay(Role.CUSTOMER, PLACED, ACCEPTED));
        assertTrue(OrderRules.roleMay(Role.RIDER, READY, PICKED_UP));
    }
}
