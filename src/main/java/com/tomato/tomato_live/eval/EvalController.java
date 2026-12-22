package com.tomato.tomato_live.eval;

import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;

import com.fasterxml.jackson.annotation.JsonProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import com.tomato.tomato_live.auth.*;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

/** Test hook for the graders. It exists only when EVAL_HOOKS_ENABLED=true. */
@RestController
@ConditionalOnProperty(name = "app.eval-hooks-enabled", havingValue = "true")
public class EvalController {

    record Near(@NotNull @DecimalMin("-85") @DecimalMax("85") Double lat,
            @NotNull @DecimalMin("-180") @DecimalMax("180") Double lng) {
    }

    record ActorsRequest(@Min(0) @Max(500) int riders, @Min(0) @Max(500) int restaurants,
            @Min(0) @Max(500) int customers, @NotNull @Valid Near near,
            @JsonProperty("rider_capacity") @Min(1) @Max(10) Integer riderCapacity) {
    }

    record Rider(UUID id, String token, int capacity) {
    }

    record Actor(UUID id, String token) {
    }

    record ActorsResponse(List<Rider> riders, List<Actor> restaurants, List<Actor> customers) {
    }

    private final UserRepository users;
    private final TokenService tokens;

    EvalController(UserRepository users, TokenService tokens) {
        this.users = users;
        this.tokens = tokens;
    }

    @PostMapping("/api/eval/actors")
    @Transactional
    public ActorsResponse actors(@Valid @RequestBody ActorsRequest request) {
        int capacity = request.riderCapacity() == null ? 2 : request.riderCapacity();
        List<Rider> riders = create(Role.RIDER, request.riders(), request.near(), capacity).stream()
                .map(u -> new Rider(u.getId(), tokens.issue(u), capacity)).toList();
        return new ActorsResponse(riders,
                actors(Role.RESTAURANT, request.restaurants(), request.near()),
                actors(Role.CUSTOMER, request.customers(), request.near()));
    }

    private List<Actor> actors(Role role, int count, Near near) {
        return create(role, count, near, null).stream()
                .map(u -> new Actor(u.getId(), tokens.issue(u))).toList();
    }

    private List<User> create(Role role, int count, Near near, Integer capacity) {
        return users.saveAll(IntStream.range(0, count).mapToObj(i -> {
            User user = new User(role, "eval-" + role.name().toLowerCase() + "-" + i);
            user.setCapacity(capacity);
            user.setLocation(near.lat(), near.lng());
            return user;
        }).toList());
    }
}
