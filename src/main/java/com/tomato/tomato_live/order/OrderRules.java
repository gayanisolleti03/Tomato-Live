package com.tomato.tomato_live.order;

import com.tomato.tomato_live.auth.Role;

/** Who may make each move. Ownership of the order is checked separately. */
public final class OrderRules {

    private OrderRules() {
    }

    public static boolean roleMay(Role role, OrderStatus from, OrderStatus to) {
        return switch (to) {
            case ACCEPTED, READY -> role == Role.RESTAURANT;
            case PICKED_UP, DELIVERED -> role == Role.RIDER;
            case CANCELLED -> switch (role) {
                case CUSTOMER -> from == OrderStatus.PLACED;
                case RESTAURANT -> from == OrderStatus.PLACED || from == OrderStatus.ACCEPTED;
                case ADMIN -> true;
                case RIDER -> false;
            };
            case PLACED -> false;
        };
    }
}
