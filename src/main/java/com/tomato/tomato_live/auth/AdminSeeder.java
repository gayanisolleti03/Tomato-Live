package com.tomato.tomato_live.auth;

import java.util.Locale;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Keeps the admin account in step with ADMIN_EMAIL and ADMIN_PASSWORD on every start,
 * so changing the password in the host settings really changes the login.
 */
@Component
public class AdminSeeder implements ApplicationRunner {

    private final UserRepository users;
    private final PasswordEncoder passwords;
    private final String email;
    private final String password;

    AdminSeeder(UserRepository users, PasswordEncoder passwords,
            @Value("${app.admin-email}") String email, @Value("${app.admin-password}") String password) {
        this.users = users;
        this.passwords = passwords;
        this.email = email.toLowerCase(Locale.ROOT);
        this.password = password;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (email.isBlank() || password.isBlank()) {
            return;
        }
        users.findByEmail(email).ifPresentOrElse(existing -> {
            // Only ever touch an admin account; a customer who registered this email is left alone.
            if (existing.getRole() == Role.ADMIN
                    && !passwords.matches(password, existing.getPasswordHash())) {
                existing.setLogin(email, passwords.encode(password));
                users.save(existing);
            }
        }, () -> {
            User admin = new User(Role.ADMIN, "Admin");
            admin.setLogin(email, passwords.encode(password));
            users.save(admin);
        });
    }
}
