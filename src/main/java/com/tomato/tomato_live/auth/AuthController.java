package com.tomato.tomato_live.auth;

import java.util.Locale;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import com.tomato.tomato_live.common.ApiException;
import com.tomato.tomato_live.common.RateLimiter;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    record RegisterRequest(@NotBlank @Size(max = 100) String name, @NotBlank @Email String email,
            @NotBlank @Size(min = 8, max = 64) String password, @NotNull Role role,
            @DecimalMin("-85") @DecimalMax("85") Double lat, @DecimalMin("-180") @DecimalMax("180") Double lng) {
    }

    record LoginRequest(@NotBlank String email, @NotBlank String password) {
    }

    record AuthResponse(UUID id, Role role, String token) {
    }

    record Me(UUID id, Role role, String name) {
    }

    private final UserRepository users;
    private final PasswordEncoder passwords;
    private final TokenService tokens;

    private final RateLimiter rateLimiter;

    AuthController(UserRepository users, PasswordEncoder passwords, TokenService tokens,
            RateLimiter rateLimiter) {
        this.rateLimiter = rateLimiter;
        this.users = users;
        this.passwords = passwords;
        this.tokens = tokens;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    AuthResponse register(@Valid @RequestBody RegisterRequest request) {
        if (request.role() == Role.ADMIN) {
            throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", "Admins cannot self-register");
        }
        String email = request.email().toLowerCase(Locale.ROOT);
        if (users.existsByEmail(email)) {
            throw new ApiException(HttpStatus.CONFLICT, "EMAIL_TAKEN", "Email is already registered");
        }
        User user = new User(request.role(), request.name());
        user.setLogin(email, passwords.encode(request.password()));
        if (request.role() == Role.RIDER) {
            user.setCapacity(2);
        }
        if (request.lat() != null && request.lng() != null) {
            user.setLocation(request.lat(), request.lng());
        }
        try {
            return response(users.save(user));
        } catch (DataIntegrityViolationException e) {
            // Two requests with the same email can both pass the check above; the database stops the second.
            throw new ApiException(HttpStatus.CONFLICT, "EMAIL_TAKEN", "Email is already registered");
        }
    }

    @PostMapping("/login")
    AuthResponse login(@Valid @RequestBody LoginRequest request) {
        // Slows down password guessing against one account.
        rateLimiter.check("login:" + request.email().toLowerCase(Locale.ROOT), 10);
        User user = users.findByEmail(request.email().toLowerCase(Locale.ROOT))
                .filter(u -> passwords.matches(request.password(), u.getPasswordHash()))
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED,
                        "BAD_CREDENTIALS", "Wrong email or password"));
        return response(user);
    }

    @GetMapping("/me")
    Me me(@AuthenticationPrincipal Jwt jwt) {
        User user = users.findById(UUID.fromString(jwt.getSubject()))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "User not found"));
        return new Me(user.getId(), user.getRole(), user.getName());
    }

    private AuthResponse response(User user) {
        return new AuthResponse(user.getId(), user.getRole(), tokens.issue(user));
    }
}
