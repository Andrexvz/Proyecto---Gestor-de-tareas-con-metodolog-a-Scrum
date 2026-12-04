package com.sena.scrum.security;

/** The raw token may leave the service only through an explicitly configured delivery channel. */
public interface PasswordResetDelivery {
    boolean isAvailable();
    void send(String email, String token);
}
