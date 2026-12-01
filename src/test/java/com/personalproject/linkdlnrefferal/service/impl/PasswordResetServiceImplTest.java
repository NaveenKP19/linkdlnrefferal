package com.personalproject.linkdlnrefferal.service.impl;

import com.personalproject.linkdlnrefferal.entity.PasswordResetToken;
import com.personalproject.linkdlnrefferal.entity.UserAccount;
import com.personalproject.linkdlnrefferal.exception.BadRequestException;
import com.personalproject.linkdlnrefferal.repository.PasswordResetTokenRepository;
import com.personalproject.linkdlnrefferal.repository.RefreshTokenRepository;
import com.personalproject.linkdlnrefferal.repository.UserAccountRepository;
import com.personalproject.linkdlnrefferal.service.PasswordResetEmailService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PasswordResetServiceImplTest {

    @Mock
    private UserAccountRepository userAccountRepository;

    @Mock
    private PasswordResetTokenRepository passwordResetTokenRepository;

    @Mock
    private RefreshTokenRepository refreshTokenRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private PasswordResetEmailService passwordResetEmailService;

    private PasswordResetServiceImpl passwordResetService;

    @BeforeEach
    void setUp() {
        passwordResetService = new PasswordResetServiceImpl(
                userAccountRepository,
                passwordResetTokenRepository,
                refreshTokenRepository,
                passwordEncoder,
                passwordResetEmailService
        );
        ReflectionTestUtils.setField(passwordResetService, "tokenTtlMinutes", 30L);
        ReflectionTestUtils.setField(passwordResetService, "frontendUrl", "https://referlink.example/");
    }

    @Test
    void requestPasswordResetStoresHashedTokenAndSendsEmail() {
        UserAccount user = user();
        when(userAccountRepository.findByEmailIgnoreCase("user@example.com"))
                .thenReturn(Optional.of(user));

        passwordResetService.requestPasswordReset(" User@Example.com ");

        ArgumentCaptor<PasswordResetToken> tokenCaptor = ArgumentCaptor.forClass(PasswordResetToken.class);
        verify(passwordResetTokenRepository).save(tokenCaptor.capture());
        PasswordResetToken savedToken = tokenCaptor.getValue();

        assertThat(savedToken.getUserId()).isEqualTo(1L);
        assertThat(savedToken.getTokenHash()).hasSize(64);
        assertThat(savedToken.getExpiresAt()).isAfter(LocalDateTime.now().plusMinutes(25));

        ArgumentCaptor<String> resetUrlCaptor = ArgumentCaptor.forClass(String.class);
        verify(passwordResetEmailService).sendPasswordResetEmail(
                eq("user@example.com"),
                eq("Test"),
                resetUrlCaptor.capture(),
                eq(30L)
        );
        assertThat(resetUrlCaptor.getValue()).startsWith("https://referlink.example/reset-password?token=");
        String rawToken = resetUrlCaptor.getValue().substring(resetUrlCaptor.getValue().indexOf("token=") + 6);
        assertThat(savedToken.getTokenHash()).isEqualTo(hash(rawToken));
    }

    @Test
    void requestPasswordResetSilentlyIgnoresUnknownEmail() {
        when(userAccountRepository.findByEmailIgnoreCase("missing@example.com"))
                .thenReturn(Optional.empty());

        passwordResetService.requestPasswordReset("missing@example.com");

        verify(passwordResetTokenRepository, org.mockito.Mockito.never()).save(any());
        verify(passwordResetEmailService, org.mockito.Mockito.never())
                .sendPasswordResetEmail(any(), any(), any(), anyLong());
    }

    @Test
    void resetPasswordUpdatesPasswordUsesTokenAndRevokesRefreshTokens() {
        PasswordResetToken resetToken = new PasswordResetToken();
        resetToken.setId(5L);
        resetToken.setUserId(1L);
        resetToken.setTokenHash(hash("raw-token"));
        resetToken.setExpiresAt(LocalDateTime.now().plusMinutes(10));

        when(passwordResetTokenRepository.findByTokenHash(hash("raw-token")))
                .thenReturn(Optional.of(resetToken));
        when(userAccountRepository.findByIdAndActiveTrue(1L)).thenReturn(Optional.of(user()));
        when(passwordEncoder.encode("new-password")).thenReturn("new-hash");

        passwordResetService.resetPassword("raw-token", "new-password");

        ArgumentCaptor<UserAccount> userCaptor = ArgumentCaptor.forClass(UserAccount.class);
        verify(userAccountRepository).save(userCaptor.capture());
        assertThat(userCaptor.getValue().getPassword()).isEqualTo("new-hash");
        assertThat(userCaptor.getValue().isPasswordConfigured()).isTrue();
        assertThat(resetToken.getUsedAt()).isNotNull();
        verify(passwordResetTokenRepository).save(resetToken);
        verify(refreshTokenRepository).deleteAllByUserId(1L);
    }

    @Test
    void resetPasswordRejectsExpiredToken() {
        PasswordResetToken resetToken = new PasswordResetToken();
        resetToken.setUserId(1L);
        resetToken.setTokenHash(hash("raw-token"));
        resetToken.setExpiresAt(LocalDateTime.now().minusMinutes(1));

        when(passwordResetTokenRepository.findByTokenHash(hash("raw-token")))
                .thenReturn(Optional.of(resetToken));

        assertThatThrownBy(() -> passwordResetService.resetPassword("raw-token", "new-password"))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Password reset link is invalid or expired");
    }

    @Test
    void setPasswordRequiresCurrentPasswordForConfiguredAccount() {
        UserAccount user = user();
        user.setPasswordConfigured(true);
        when(userAccountRepository.findByIdAndActiveTrue(1L)).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> passwordResetService.setPassword(1L, " ", "new-password"))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Current password is required");
    }

    @Test
    void setPasswordAllowsLinkedInOnlyAccountWithoutCurrentPassword() {
        UserAccount user = user();
        user.setPasswordConfigured(false);
        when(userAccountRepository.findByIdAndActiveTrue(1L)).thenReturn(Optional.of(user));
        when(passwordEncoder.encode("new-password")).thenReturn("new-hash");

        passwordResetService.setPassword(1L, null, "new-password");

        assertThat(user.getPassword()).isEqualTo("new-hash");
        assertThat(user.isPasswordConfigured()).isTrue();
        verify(userAccountRepository).save(user);
    }

    private UserAccount user() {
        UserAccount user = new UserAccount();
        user.setId(1L);
        user.setFirstName("Test");
        user.setLastName("User");
        user.setEmail("user@example.com");
        user.setPassword("hash");
        user.setPasswordConfigured(true);
        user.setPhoneNumber("");
        user.setLocation("");
        user.setLinkedinProfileUrl("");
        user.setActive(true);
        return user;
    }

    private String hash(String value) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8))
            );
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }
}
