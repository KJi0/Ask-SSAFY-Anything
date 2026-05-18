package com.ssafy.bot.controller;

import com.ssafy.bot.domain.User;
import com.ssafy.bot.dto.SignupRequest;
import com.ssafy.bot.dto.SignupResponse;
import com.ssafy.bot.service.JwtService;
import com.ssafy.bot.service.UserService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AuthController {

    private final UserService userService;
    private final JwtService jwtService;

    public AuthController(UserService userService, JwtService jwtService) {
        this.userService = userService;
        this.jwtService = jwtService;
    }

    @PostMapping("/api/auth/signup")
    @ResponseStatus(HttpStatus.CREATED)
    public SignupResponse signup(@Valid @RequestBody SignupRequest request) {
        User user = userService.signup(request);
        String accessToken = jwtService.createAccessToken(user);
        return SignupResponse.from(user, accessToken);
    }
}
