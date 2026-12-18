package com.hiresense.auth;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Revokes every refresh token of a user in its own transaction so the change
 * commits even when the caller afterwards throws an authentication error.
 */
@Component
public class TokenFamilyRevoker {
    private final RefreshTokenRepository refreshTokens;

    public TokenFamilyRevoker(RefreshTokenRepository refreshTokens) {
        this.refreshTokens = refreshTokens;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public int revokeAll(UUID userId) {
        return refreshTokens.revokeAllForUser(userId);
    }
}
