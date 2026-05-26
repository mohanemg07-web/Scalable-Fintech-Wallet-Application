package com.wallet.service;

import com.wallet.dto.AuthResponse;
import com.wallet.dto.LoginRequest;
import com.wallet.dto.RegisterRequest;
import com.wallet.exception.ApiException;
import com.wallet.model.Account;
import com.wallet.model.User;
import com.wallet.repository.AccountRepository;
import com.wallet.repository.UserRepository;
import com.wallet.security.JwtService;
import io.jsonwebtoken.Claims;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final AccountRepository accountRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final RedisService redisService;

    public AuthService(UserRepository userRepository,
                       AccountRepository accountRepository,
                       PasswordEncoder passwordEncoder,
                       JwtService jwtService,
                       RedisService redisService) {
        this.userRepository = userRepository;
        this.accountRepository = accountRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.redisService = redisService;
    }

    @Transactional
    public AuthResponse register(RegisterRequest req) {
        if (userRepository.existsByEmail(req.email())) {
            throw new ApiException("EMAIL_TAKEN", "Email already registered", HttpStatus.CONFLICT);
        }
        User user = User.builder()
                .email(req.email())
                .name(req.name())
                .passwordHash(passwordEncoder.encode(req.password()))
                .role("USER")
                .build();
        User saved = userRepository.save(user);

        Account account = Account.builder()
                .userId(saved.getId())
                .currency("USD")
                .balance(BigDecimal.ZERO)
                .build();
        accountRepository.save(account);

        return buildAuthResponse(saved);
    }

    public AuthResponse login(LoginRequest req) {
        User user = userRepository.findByEmail(req.email())
                .orElseThrow(() -> new ApiException("INVALID_CREDENTIALS", "Invalid email or password", HttpStatus.UNAUTHORIZED));
        if (user.getPasswordHash() == null || !passwordEncoder.matches(req.password(), user.getPasswordHash())) {
            throw new ApiException("INVALID_CREDENTIALS", "Invalid email or password", HttpStatus.UNAUTHORIZED);
        }
        return buildAuthResponse(user);
    }

    public AuthResponse refresh(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            throw new ApiException("INVALID_REFRESH", "Missing refresh token", HttpStatus.UNAUTHORIZED);
        }
        if (redisService.isRefreshBlacklisted(refreshToken)) {
            throw new ApiException("INVALID_REFRESH", "Refresh token revoked", HttpStatus.UNAUTHORIZED);
        }
        try {
            Claims claims = jwtService.parse(refreshToken);
            if (!"refresh".equals(claims.get("type"))) {
                throw new ApiException("INVALID_REFRESH", "Not a refresh token", HttpStatus.UNAUTHORIZED);
            }
            UUID userId = UUID.fromString(claims.getSubject());
            User user = userRepository.findById(userId)
                    .orElseThrow(() -> new ApiException("USER_NOT_FOUND", "User missing", HttpStatus.UNAUTHORIZED));
            return buildAuthResponse(user);
        } catch (ApiException e) {
            throw e;
        } catch (Exception e) {
            throw new ApiException("INVALID_REFRESH", "Refresh token invalid", HttpStatus.UNAUTHORIZED);
        }
    }

    private AuthResponse buildAuthResponse(User user) {
        String token = jwtService.generateToken(user.getId().toString(),
                Map.of("email", user.getEmail(), "role", user.getRole()));
        String refresh = jwtService.generateRefreshToken(user.getId().toString());
        return new AuthResponse(token, refresh, user.getId(), user.getEmail(), user.getName(), user.getRole());
    }
}
