package com.tomato.tomato_live.auth;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.*;

@Entity
@Table(name = "users")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Enumerated(EnumType.STRING)
    private Role role;

    private String email;
    private String passwordHash;
    private String name;
    private Integer capacity; // riders only
    private Double lat;
    private Double lng;
    private Instant createdAt = Instant.now();

    protected User() {
    }

    public User(Role role, String name) {
        this.role = role;
        this.name = name;
    }

    public void setLogin(String email, String passwordHash) {
        this.email = email;
        this.passwordHash = passwordHash;
    }

    public void setCapacity(Integer capacity) {
        this.capacity = capacity;
    }

    public void setLocation(double lat, double lng) {
        this.lat = lat;
        this.lng = lng;
    }

    public UUID getId() { return id; }
    public Role getRole() { return role; }
    public String getEmail() { return email; }
    public String getPasswordHash() { return passwordHash; }
    public String getName() { return name; }
    public Integer getCapacity() { return capacity; }
}
