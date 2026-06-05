package org.kgmm.server;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

class Session {

    private final String token;
    private final String username;
    private final Role role;
    private final AtomicReference<Instant> lastActive = new AtomicReference<>(Instant.now());

    private Session(String token, String username, Role role) {
        this.token = token;
        this.username = username;
        this.role = role;
    }

    static Session create(String username, Role role) {
        return new Session(UUID.randomUUID().toString(), username, role);
    }

    String token() {
        return token;
    }

    String username() {
        return username;
    }

    Role role() {
        return role;
    }

    void touch() {
        lastActive.set(Instant.now());
    }

    boolean isExpired(int maxIdleMinutes) {
        return Duration.between(lastActive.get(), Instant.now()).toMinutes() >= maxIdleMinutes;
    }
}