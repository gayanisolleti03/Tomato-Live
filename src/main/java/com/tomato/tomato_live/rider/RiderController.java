package com.tomato.tomato_live.rider;

import java.time.Instant;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import com.tomato.tomato_live.common.ApiException;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

@RestController
@RequestMapping("/api/riders/{id}/location")
public class RiderController {

    record Ping(@NotNull @DecimalMin("-85") @DecimalMax("85") Double lat,
            @NotNull @DecimalMin("-180") @DecimalMax("180") Double lng) {
    }

    record LocationView(boolean online, Double lat, Double lng, Instant lastSeen) {
    }

    private final RiderLocations locations;

    RiderController(RiderLocations locations) {
        this.locations = locations;
    }

    /** Sent every 5 seconds. Deliberately does not touch PostgreSQL. */
    @PostMapping
    @PreAuthorize("hasRole('RIDER')")
    LocationView ping(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @Valid @RequestBody Ping ping) {
        requireSelf(jwt, id);
        locations.ping(id, ping.lat(), ping.lng());
        return new LocationView(true, ping.lat(), ping.lng(), Instant.now());
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('RIDER', 'ADMIN')")
    LocationView get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        if (!"ADMIN".equals(jwt.getClaimAsString("role"))) {
            requireSelf(jwt, id);
        }
        return locations.position(id)
                .map(p -> new LocationView(true, p.lat(), p.lng(), Instant.ofEpochMilli(p.lastSeenMillis())))
                .orElseGet(() -> new LocationView(false, null, null, null));
    }

    private static void requireSelf(Jwt jwt, UUID riderId) {
        if (!jwt.getSubject().equals(riderId.toString())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", "You are not allowed to do this");
        }
    }
}
