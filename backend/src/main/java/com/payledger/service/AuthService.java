package com.payledger.service;

import com.payledger.dto.request.LoginRequest;
import com.payledger.dto.request.RegisterRequest;
import com.payledger.dto.response.AuthResponse;
import com.payledger.entity.RefreshToken;
import com.payledger.entity.User;
import com.payledger.entity.Wallet;
import com.payledger.enums.Role;
import com.payledger.enums.WalletStatus;
import com.payledger.exception.InvalidCredentialsException;
import com.payledger.exception.InvalidRefreshTokenException;
import com.payledger.repository.RefreshTokenRepository;
import com.payledger.repository.UserRepository;
import com.payledger.repository.WalletRepository;
import com.payledger.security.JwtUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final WalletRepository walletRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;
    private final AuditService auditService;

    @Value("${payledger.jwt.refresh-expiration-ms}")
    private long refreshExpirationMs;

    @Transactional
    public void register(RegisterRequest request) {
        if (userRepository.existsByEmail(request.getEmail())) {
            throw new InvalidCredentialsException("Email is already registered");
        }

        User user = User.builder()
                .email(request.getEmail())
                .passwordHash(passwordEncoder.encode(request.getPassword()))
                .role(Role.USER)
                .build();
        user = userRepository.save(user);

        Wallet wallet = Wallet.builder()
                .user(user)
                .balance(new BigDecimal("0.00"))
                .status(WalletStatus.ACTIVE)
                .build();
        walletRepository.save(wallet);

        auditService.logAction(user, "USER_REGISTRATION", "Registered user and created active wallet.");
    }

    @Transactional
    public AuthResponse login(LoginRequest request) {
        User user = userRepository.findByEmail(request.getEmail())
                .orElseThrow(() -> new InvalidCredentialsException("Invalid email or password"));

        if (!passwordEncoder.matches(request.getPassword(), user.getPasswordHash())) {
            throw new InvalidCredentialsException("Invalid email or password");
        }

        String accessToken = jwtUtil.generateAccessToken(user.getId().toString(), user.getEmail(), user.getRole().name());
        String rawRefreshToken = UUID.randomUUID().toString();
        String hashedToken = hashToken(rawRefreshToken);

        RefreshToken refreshToken = RefreshToken.builder()
                .user(user)
                .tokenHash(hashedToken)
                .expiresAt(LocalDateTime.now().plusNanos(refreshExpirationMs * 1000000))
                .revoked(false)
                .build();
        refreshTokenRepository.save(refreshToken);

        auditService.logAction(user, "USER_LOGIN", "User logged in successfully.");

        return AuthResponse.builder()
                .accessToken(accessToken)
                .refreshToken(rawRefreshToken)
                .expiresInSeconds(15 * 60) // 15 mins
                .build();
    }

    @Transactional
    public AuthResponse refresh(String rawRefreshToken) {
        String hashedToken = hashToken(rawRefreshToken);
        RefreshToken oldToken = refreshTokenRepository.findByTokenHash(hashedToken)
                .orElseThrow(() -> new InvalidRefreshTokenException("Invalid refresh token"));

        if (oldToken.isRevoked() || oldToken.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw new InvalidRefreshTokenException("Refresh token is revoked or expired");
        }

        // Revoke the old token
        oldToken.setRevoked(true);
        refreshTokenRepository.save(oldToken);

        User user = oldToken.getUser();

        // Generate new token pair
        String newAccessToken = jwtUtil.generateAccessToken(user.getId().toString(), user.getEmail(), user.getRole().name());
        String newRawRefreshToken = UUID.randomUUID().toString();
        String newHashedToken = hashToken(newRawRefreshToken);

        RefreshToken newToken = RefreshToken.builder()
                .user(user)
                .tokenHash(newHashedToken)
                .expiresAt(LocalDateTime.now().plusNanos(refreshExpirationMs * 1000000))
                .revoked(false)
                .build();
        refreshTokenRepository.save(newToken);

        auditService.logAction(user, "TOKEN_REFRESH", "Rotated refresh token.");

        return AuthResponse.builder()
                .accessToken(newAccessToken)
                .refreshToken(newRawRefreshToken)
                .expiresInSeconds(15 * 60)
                .build();
    }

    @Transactional
    public void logout(String rawRefreshToken) {
        String hashedToken = hashToken(rawRefreshToken);
        refreshTokenRepository.findByTokenHash(hashedToken).ifPresent(token -> {
            token.setRevoked(true);
            refreshTokenRepository.save(token);
            auditService.logAction(token.getUser(), "USER_LOGOUT", "User logged out.");
        });
    }

    private String hashToken(String token) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(token.getBytes(StandardCharsets.UTF_8));
            StringBuilder hexString = new StringBuilder();
            for (byte b : hash) {
                String hex = Integer.toHexString(0xff & b);
                if (hex.length() == 1) {
                    hexString.append('0');
                }
                hexString.append(hex);
            }
            return hexString.toString();
        } catch (Exception ex) {
            throw new RuntimeException("Error hashing token", ex);
        }
    }
}
