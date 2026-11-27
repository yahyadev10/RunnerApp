package com.pacepilot.auth;

import com.pacepilot.auth.dto.AuthResponse;
import com.pacepilot.auth.dto.LoginRequest;
import com.pacepilot.auth.dto.RegisterRequest;
import com.pacepilot.auth.dto.UserResponse;
import com.pacepilot.common.error.ConflictException;
import com.pacepilot.common.error.InvalidCredentialsException;
import com.pacepilot.common.error.InvalidTokenException;
import com.pacepilot.config.AppProperties;
import com.pacepilot.user.User;
import com.pacepilot.user.UserRepository;
import java.time.Instant;
import java.util.Locale;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class AuthService {

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final AppProperties appProperties;

    public AuthService(UserRepository userRepository,
                       RefreshTokenRepository refreshTokenRepository,
                       PasswordEncoder passwordEncoder,
                       AuthenticationManager authenticationManager,
                       JwtService jwtService,
                       AppProperties appProperties) {
        this.userRepository = userRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.jwtService = jwtService;
        this.appProperties = appProperties;
    }

    public AuthResponse register(RegisterRequest request) {
        String email = normalizeEmail(request.email());
        if (userRepository.existsByEmail(email)) {
            throw new ConflictException("An account with this email already exists");
        }

        User user = new User();
        user.setEmail(email);
        user.setFullName(request.fullName().trim());
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setRole("USER");
        user.setEnabled(true);

        User saved = userRepository.save(user);
        return issueTokens(saved);
    }

    public AuthResponse login(LoginRequest request) {
        String email = normalizeEmail(request.email());
        try {
            Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(email, request.password()));
            User user = (User) authentication.getPrincipal();
            return issueTokens(user);
        } catch (AuthenticationException exception) {
            throw new InvalidCredentialsException("Invalid email or password");
        }
    }

    public AuthResponse refresh(String rawRefreshToken) {
        String tokenHash = HashUtils.sha256Hex(rawRefreshToken);
        RefreshToken stored = refreshTokenRepository.findByTokenHash(tokenHash)
            .orElseThrow(() -> new InvalidTokenException("Refresh token is invalid or expired"));

        if (stored.isRevoked()) {
            throw new InvalidTokenException("Refresh token has already been revoked");
        }
        if (!stored.getExpiresAt().isAfter(Instant.now())) {
            throw new InvalidTokenException("Refresh token is invalid or expired");
        }

        User user = stored.getUser();
        if (!user.isEnabled()) {
            throw new InvalidTokenException("Account is disabled");
        }

        stored.setRevoked(true);
        refreshTokenRepository.save(stored);

        return issueTokens(user);
    }

    public void logout(String rawRefreshToken) {
        String tokenHash = HashUtils.sha256Hex(rawRefreshToken);
        refreshTokenRepository.findByTokenHash(tokenHash).ifPresent(token -> {
            if (!token.isRevoked()) {
                token.setRevoked(true);
                refreshTokenRepository.save(token);
            }
        });
    }

    @Transactional(readOnly = true)
    public UserResponse currentUser(User user) {
        return UserResponse.from(user);
    }

    private AuthResponse issueTokens(User user) {
        String accessToken = jwtService.generateAccessToken(user);
        String rawRefreshToken = TokenGenerator.generate();

        RefreshToken refreshToken = new RefreshToken();
        refreshToken.setTokenHash(HashUtils.sha256Hex(rawRefreshToken));
        refreshToken.setUser(user);
        refreshToken.setExpiresAt(Instant.now().plus(appProperties.jwt().refreshTokenTtl()));
        refreshToken.setRevoked(false);
        refreshTokenRepository.save(refreshToken);

        return new AuthResponse(
            accessToken,
            rawRefreshToken,
            "Bearer",
            jwtService.accessTokenTtlSeconds(),
            UserResponse.from(user)
        );
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
