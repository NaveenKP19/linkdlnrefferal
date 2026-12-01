package com.personalproject.linkdlnrefferal.service.impl;

import com.personalproject.linkdlnrefferal.entity.PasswordResetToken;
import com.personalproject.linkdlnrefferal.entity.UserAccount;
import com.personalproject.linkdlnrefferal.exception.BadRequestException;
import com.personalproject.linkdlnrefferal.repository.PasswordResetTokenRepository;
import com.personalproject.linkdlnrefferal.repository.RefreshTokenRepository;
import com.personalproject.linkdlnrefferal.repository.UserAccountRepository;
import com.personalproject.linkdlnrefferal.service.PasswordResetEmailService;
import com.personalproject.linkdlnrefferal.service.PasswordResetService;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;

@Service
@RequiredArgsConstructor
@Transactional
public class PasswordResetServiceImpl implements PasswordResetService {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final UserAccountRepository userAccountRepository;
    private final PasswordResetTokenRepository passwordResetTokenRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final PasswordResetEmailService passwordResetEmailService;

    @Value("${app.password-reset.token-ttl-minutes:30}")
    private long tokenTtlMinutes;

    @Value("${app.frontend-url:http://localhost:4200}")
    private String frontendUrl;

    @Override
    public void requestPasswordReset(String email) {
        String normalizedEmail = normalizeEmail(email);
        LocalDateTime now = LocalDateTime.now();
        passwordResetTokenRepository.deleteAllByExpiresAtBefore(now);

        userAccountRepository.findByEmailIgnoreCase(normalizedEmail)
                .filter(user -> Boolean.TRUE.equals(user.getActive()))
                .ifPresent(user -> createAndSendResetToken(user, now));
    }

    @Override
    public void resetPassword(String token, String newPassword) {
        LocalDateTime now = LocalDateTime.now();
        PasswordResetToken resetToken = passwordResetTokenRepository.findByTokenHash(hashToken(token))
                .filter(stored -> stored.getUsedAt() == null)
                .filter(stored -> stored.getExpiresAt().isAfter(now))
                .orElseThrow(() -> new BadRequestException("Password reset link is invalid or expired"));

        UserAccount user = userAccountRepository.findByIdAndActiveTrue(resetToken.getUserId())
                .orElseThrow(() -> new BadRequestException("Password reset link is invalid or expired"));

        user.setPassword(passwordEncoder.encode(newPassword));
        user.setPasswordConfigured(true);
        userAccountRepository.save(user);

        resetToken.setUsedAt(now);
        passwordResetTokenRepository.save(resetToken);
        refreshTokenRepository.deleteAllByUserId(user.getId());
    }

    @Override
    public void setPassword(Long userId, String currentPassword, String newPassword) {
        UserAccount user = userAccountRepository.findByIdAndActiveTrue(userId)
                .orElseThrow(() -> new BadRequestException("User account not found"));

        if (user.isPasswordConfigured()) {
            if (currentPassword == null || currentPassword.isBlank()) {
                throw new BadRequestException("Current password is required");
            }
            if (!passwordEncoder.matches(currentPassword, user.getPassword())) {
                throw new BadRequestException("Current password is incorrect");
            }
        }

        user.setPassword(passwordEncoder.encode(newPassword));
        user.setPasswordConfigured(true);
        userAccountRepository.save(user);
    }

    private void createAndSendResetToken(UserAccount user, LocalDateTime now) {
        passwordResetTokenRepository.deleteAllByUserId(user.getId());

        String rawToken = generateToken();
        PasswordResetToken resetToken = new PasswordResetToken();
        resetToken.setUserId(user.getId());
        resetToken.setTokenHash(hashToken(rawToken));
        resetToken.setExpiresAt(now.plusMinutes(tokenTtlMinutes));
        passwordResetTokenRepository.save(resetToken);

        String resetUrl = buildResetUrl(rawToken);
        passwordResetEmailService.sendPasswordResetEmail(
                user.getEmail(),
                user.getFirstName(),
                resetUrl,
                tokenTtlMinutes
        );
    }

    private String buildResetUrl(String rawToken) {
        String baseUrl = frontendUrl == null ? "" : frontendUrl.trim();
        if (baseUrl.endsWith("/")) {
            baseUrl = baseUrl.substring(0, baseUrl.length() - 1);
        }
        return baseUrl + "/reset-password?token=" + rawToken;
    }

    private String generateToken() {
        byte[] bytes = new byte[32];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private String hashToken(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 algorithm unavailable", exception);
        }
    }

    private String normalizeEmail(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }
}
