package com.ssafy.bot.service;

import com.ssafy.bot.domain.AuthProvider;
import com.ssafy.bot.domain.User;
import com.ssafy.bot.dto.SignupRequest;
import com.ssafy.bot.exception.DuplicateEmailException;
import com.ssafy.bot.exception.InvalidCredentialsException;
import com.ssafy.bot.repository.UserRepository;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    public UserService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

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

        try {
            return userRepository.save(user);
        } catch (DuplicateKeyException e) {
            throw new DuplicateEmailException(email);
        }
    }

    public User authenticate(String email, String password) {
        User user = userRepository.findActiveByEmail(normalizeEmail(email))
                .orElseThrow(InvalidCredentialsException::new);

        if (!passwordEncoder.matches(password, user.password())) {
            throw new InvalidCredentialsException();
        }

        return user;
    }

    public User findOrCreateKakaoUser(String kakaoId, String email, String nickname) {
        String resolvedEmail = resolveKakaoEmail(kakaoId, email);
        return userRepository.findActiveByEmail(resolvedEmail)
                .orElseGet(() -> saveKakaoUser(resolvedEmail, resolveKakaoNickname(nickname)));
    }

    public User findActiveById(String userId) {
        return userRepository.findActiveById(userId)
                .orElseThrow(InvalidCredentialsException::new);
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private String hashPassword(String password) {
        return passwordEncoder.encode(password);
    }

    private User saveKakaoUser(String email, String nickname) {
        User user = new User(
                UUID.randomUUID().toString(),
                email,
                "",
                nickname,
                AuthProvider.KAKAO,
                Instant.now(),
                null
        );

        try {
            return userRepository.save(user);
        } catch (DuplicateKeyException e) {
            return userRepository.findActiveByEmail(email)
                    .orElseThrow(() -> new DuplicateEmailException(email));
        }
    }

    private String resolveKakaoEmail(String kakaoId, String email) {
        if (email != null && !email.isBlank()) {
            return normalizeEmail(email);
        }
        return "kakao_" + kakaoId + "@kakao.local";
    }

    private String resolveKakaoNickname(String nickname) {
        if (nickname != null && !nickname.isBlank()) {
            return nickname.trim();
        }
        return "Kakao User";
    }
}
