package com.ssafy.bot.service;

import com.ssafy.bot.dao.UserDao;
import com.ssafy.bot.dao.SocialAccountDao;
import com.ssafy.bot.domain.AuthProvider;
import com.ssafy.bot.domain.User;
import com.ssafy.bot.dto.SignupRequest;
import com.ssafy.bot.exception.DuplicateEmailException;
import com.ssafy.bot.exception.InvalidCredentialsException;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

@Service
public class UserService {

    private final UserDao userDao;
    private final SocialAccountDao socialAccountDao;
    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    public UserService(UserDao userDao, SocialAccountDao socialAccountDao) {
        this.userDao = userDao;
        this.socialAccountDao = socialAccountDao;
    }

    public User signup(SignupRequest request) {
        String email = normalizeEmail(request.email());
        String nickname = request.nickname().trim();
        String password = hashPassword(request.password());

        User user = User.builder()
                .userId(UUID.randomUUID().toString())
                .email(email)
                .password(password)
                .nickname(nickname)
                .authProvider(AuthProvider.LOCAL)
                .createdAt(Instant.now())
                .build();

        try {
            userDao.insert(user);
            return user;
        } catch (DuplicateKeyException e) {
            throw new DuplicateEmailException(email);
        }
    }

    public User authenticate(String email, String password) {
        User user = userDao.findActiveByEmail(normalizeEmail(email))
                .orElseThrow(InvalidCredentialsException::new);

        if (!passwordEncoder.matches(password, user.getPassword())) {
            throw new InvalidCredentialsException();
        }

        return user;
    }

    public User findOrCreateKakaoUser(String kakaoId, String email, String nickname) {
        String resolvedEmail = resolveKakaoEmail(kakaoId, email);
        return userDao.findActiveByEmail(resolvedEmail)
                .orElseGet(() -> saveKakaoUser(resolvedEmail, resolveKakaoNickname(nickname)));
    }

    public User findActiveById(String userId) {
        return userDao.findActiveById(userId)
                .orElseThrow(InvalidCredentialsException::new);
    }

    public void withdraw(String userId) {
        socialAccountDao.deleteByUserId(userId);
        userDao.anonymizeAndSoftDelete(userId);
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private String hashPassword(String password) {
        return passwordEncoder.encode(password);
    }

    private User saveKakaoUser(String email, String nickname) {
        User user = User.builder()
                .userId(UUID.randomUUID().toString())
                .email(email)
                .password("")
                .nickname(nickname)
                .authProvider(AuthProvider.KAKAO)
                .createdAt(Instant.now())
                .build();

        try {
            userDao.insert(user);
            return user;
        } catch (DuplicateKeyException e) {
            return userDao.findActiveByEmail(email)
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
