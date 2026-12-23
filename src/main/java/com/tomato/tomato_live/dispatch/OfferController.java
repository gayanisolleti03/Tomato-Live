package com.tomato.tomato_live.dispatch;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import com.tomato.tomato_live.common.ApiException;

@RestController
@RequestMapping("/api/riders/{id}/offers")
@PreAuthorize("hasRole('RIDER')")
public class OfferController {

    private final OfferService service;

    OfferController(OfferService service) {
        this.service = service;
    }

    @GetMapping
    Map<String, List<OfferService.Offer>> offers(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        requireSelf(jwt, id);
        return Map.of("offers", service.open(id));
    }

    @PostMapping("/{offerId}/accept")
    OfferService.Offer accept(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id, @PathVariable UUID offerId) {
        requireSelf(jwt, id);
        return service.accept(id, offerId);
    }

    private static void requireSelf(Jwt jwt, UUID riderId) {
        if (!jwt.getSubject().equals(riderId.toString())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", "You are not allowed to do this");
        }
    }
}
