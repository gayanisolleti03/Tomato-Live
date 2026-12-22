package com.tomato.tomato_live.auth;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasRole('ADMIN')")
public class AdminController {

    private final UserRepository users;

    AdminController(UserRepository users) {
        this.users = users;
    }

    @GetMapping("/users/count")
    Map<Role, Long> count() {
        Map<Role, Long> result = new LinkedHashMap<>();
        for (Role role : Role.values()) {
            result.put(role, users.countByRole(role));
        }
        return result;
    }
}
