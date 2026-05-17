package com.ssafy.bot.service;

import com.ssafy.bot.domain.AuthProvider;
import com.ssafy.bot.domain.User;
import com.ssafy.bot.dto.SignupRequest;
import com.ssafy.bot.exception.DuplicateEmailException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class UserService {

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
    private final Map<String, User> usersByEmail = new ConcurrentHashMap<>();

    public User signup(SignupRequest request) {
        String email = normalizeEmail(request.email());
        String nickname = request.nickname().trim();
        String password = hashPassword(request.password());

        User user = new User(
                UUID.randomUUID().toString(),
                email,
                password,
                nickname,
                AuthProvider.LOCAL,
                Instant.now(),
                null
        );

        usersByEmail.compute(email, (key, existing) -> {
            if (existing != null && !existing.isDeleted()) {
                throw new DuplicateEmailException(email);
            }
            return user;
        });
        return user;
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private String hashPassword(String password) {
        return passwordEncoder.encode(password);
    }
}
