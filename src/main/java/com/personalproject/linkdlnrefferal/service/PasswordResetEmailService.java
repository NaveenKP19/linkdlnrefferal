package com.personalproject.linkdlnrefferal.service;

public interface PasswordResetEmailService {

    void sendPasswordResetEmail(String to, String firstName, String resetUrl, long expiresInMinutes);
}
