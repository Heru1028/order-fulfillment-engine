package com.herubey.fulfillment.security;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class DataInitializer implements CommandLineRunner {

    private final AppUserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    public void run(String... args) {
        seedUser("operator@fulfillment.dev", "Operations Lead", "demo1234", "OPERATOR");
        seedUser("admin@fulfillment.dev", "System Admin", "admin1234", "ADMIN");
    }

    private void seedUser(String email, String fullName, String rawPassword, String role) {
        if (userRepository.findByEmailIgnoreCase(email).isEmpty()) {
            userRepository.save(AppUser.builder()
                    .id(UUID.randomUUID())
                    .email(email)
                    .fullName(fullName)
                    .passwordHash(passwordEncoder.encode(rawPassword))
                    .role(role)
                    .createdAt(Instant.now())
                    .build());
        }
    }
}
