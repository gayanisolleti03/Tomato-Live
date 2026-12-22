package com.tomato.tomato_live.auth;

import java.util.Locale;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/** Creates the admin account at startup from ADMIN_EMAIL and ADMIN_PASSWORD. */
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
        if (email.isBlank() || password.isBlank() || users.existsByEmail(email)) {
            return;
        }
        User admin = new User(Role.ADMIN, "Admin");
        admin.setLogin(email, passwords.encode(password));
        users.save(admin);
    }
}
