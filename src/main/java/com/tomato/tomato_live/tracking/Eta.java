package com.tomato.tomato_live.tracking;

/** A simple arrival estimate from straight-line distance, average speed and preparation time. */
final class Eta {

    static final double SPEED_METRES_PER_SECOND = 20_000.0 / 3600; // 20 km/h in city traffic
    static final double ROAD_FACTOR = 1.3; // roads are longer than a straight line
    static final long PREPARATION_SECONDS = 600;

    record Point(double lat, double lng) {
    }

    private Eta() {
    }

    /** Null when there is nothing left to wait for, or not enough is known. */
    static Long seconds(String status, Point rider, Point restaurant, Point customer, long secondsSinceOrder) {
        if ("DELIVERED".equals(status) || "CANCELLED".equals(status)) {
            return null;
        }
        if ("PICKED_UP".equals(status)) {
            return rider == null || customer == null ? null : travel(rider, customer);
        }
        if (restaurant == null) {
            return null;
        }
        long cooking = "READY".equals(status) ? 0 : Math.max(0, PREPARATION_SECONDS - secondsSinceOrder);
        long toRestaurant = rider == null ? 0 : travel(rider, restaurant);
        long toCustomer = customer == null ? 0 : travel(restaurant, customer);
        // The food and the rider get ready in parallel, so take whichever is slower.
        return Math.max(cooking, toRestaurant) + toCustomer;
    }

    private static long travel(Point a, Point b) {
        return Math.round(metres(a, b) * ROAD_FACTOR / SPEED_METRES_PER_SECOND);
    }

    /** Haversine formula: distance between two points on the Earth. */
    static double metres(Point a, Point b) {
        double dLat = Math.toRadians(b.lat() - a.lat());
        double dLng = Math.toRadians(b.lng() - a.lng());
        double h = Math.pow(Math.sin(dLat / 2), 2) + Math.cos(Math.toRadians(a.lat()))
                * Math.cos(Math.toRadians(b.lat())) * Math.pow(Math.sin(dLng / 2), 2);
        return 2 * 6_371_000 * Math.asin(Math.sqrt(h));
    }
}
