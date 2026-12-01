package com.personalproject.linkdlnrefferal.service;

public interface PasswordResetService {

    void requestPasswordReset(String email);

    void resetPassword(String token, String newPassword);

    void setPassword(Long userId, String currentPassword, String newPassword);
}
