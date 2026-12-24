package com.tomato.tomato_live.support;

/**
 * Why an order is late, decided by fixed rules on stored data, never by the AI model.
 * Each stage has its own time limit.
 */
public enum DelayReason {

    NONE("The order is on time."),
    CANCELLED("The order was cancelled."),
    AWAITING_PAYMENT("Payment has not been received yet."),
    RESTAURANT_NOT_ACCEPTED("The restaurant has not accepted the order yet."),
    SLOW_PREPARATION("The restaurant is taking longer than usual to prepare the food."),
    NO_RIDER_AVAILABLE("The food is ready, but no rider has accepted it yet."),
    PICKUP_DELAYED("A rider is assigned but has not picked up the food yet."),
    RIDER_OFFLINE("The rider's location is not updating at the moment."),
    SLOW_DELIVERY("The ride to you is taking longer than usual.");

    private final String explanation;

    DelayReason(String explanation) {
        this.explanation = explanation;
    }

    public String explanation() {
        return explanation;
    }

    static DelayReason of(String status, boolean paid, boolean hasRider, boolean riderOnline, long minutesInStatus) {
        return switch (status) {
            case "PLACED" -> minutesInStatus < 5 ? NONE : paid ? RESTAURANT_NOT_ACCEPTED : AWAITING_PAYMENT;
            case "ACCEPTED" -> minutesInStatus < 15 ? NONE : SLOW_PREPARATION;
            case "READY" -> !hasRider
                    ? (minutesInStatus < 3 ? NONE : NO_RIDER_AVAILABLE)
                    : (minutesInStatus < 10 ? NONE : PICKUP_DELAYED);
            case "PICKED_UP" -> !riderOnline ? RIDER_OFFLINE : minutesInStatus < 30 ? NONE : SLOW_DELIVERY;
            case "CANCELLED" -> CANCELLED;
            default -> NONE;
        };
    }
}
