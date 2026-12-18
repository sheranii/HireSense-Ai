package com.hiresense.auth;

import com.hiresense.audit.AuditService;
import com.hiresense.auth.dto.AuthDtos.AuthResponse;
import com.hiresense.auth.dto.AuthDtos.LoginRequest;
import com.hiresense.auth.dto.AuthDtos.RegisterRequest;
import com.hiresense.auth.dto.AuthDtos.UserMe;
import com.hiresense.common.ApiException;
import com.hiresense.security.JwtService;
import com.hiresense.user.CandidateProfile;
import com.hiresense.user.RecruiterProfile;
import com.hiresense.user.Role;
import com.hiresense.user.RoleRepository;
import com.hiresense.user.User;
import com.hiresense.user.UserRepository;
import jakarta.persistence.EntityManager;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Service
public class AuthService {
    private final UserRepository users;
    private final RoleRepository roles;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final AuditService audit;
    private final EntityManager entityManager;
    private final TokenFamilyRevoker revoker;

    public AuthService(UserRepository users, RoleRepository roles, RefreshTokenRepository refreshTokens,
                       PasswordEncoder passwordEncoder, AuthenticationManager authenticationManager,
                       JwtService jwtService, AuditService audit, EntityManager entityManager,
                       TokenFamilyRevoker revoker) {
        this.users = users;
        this.roles = roles;
        this.refreshTokens = refreshTokens;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.jwtService = jwtService;
        this.audit = audit;
        this.entityManager = entityManager;
        this.revoker = revoker;
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String email = request.email().trim().toLowerCase();
        if (users.existsByEmailIgnoreCase(email)) {
            throw ApiException.conflict("An account with this email already exists");
        }
        Role role = roles.findByName(request.role())
                .orElseThrow(() -> ApiException.badRequest("Unknown role"));

        User user = new User();
        user.email = email;
        user.fullName = request.fullName().trim();
        user.passwordHash = passwordEncoder.encode(request.password());
        user.roles.add(role);
        users.save(user);

        if ("CANDIDATE".equals(role.name)) {
            CandidateProfile profile = new CandidateProfile();
            profile.user = user;
            entityManager.persist(profile);
        } else {
            RecruiterProfile profile = new RecruiterProfile();
            profile.user = user;
            profile.companyName = request.companyName() == null || request.companyName().isBlank()
                    ? null : request.companyName().trim();
            entityManager.persist(profile);
        }
        audit.record(user.id, "USER_REGISTERED", "USER", user.id.toString(), Map.of("role", role.name));
        return issueTokens(user);
    }

    @Transactional
    public AuthResponse login(LoginRequest request) {
        String email = request.email().trim().toLowerCase();
        try {
            authenticationManager.authenticate(new UsernamePasswordAuthenticationToken(email, request.password()));
        } catch (BadCredentialsException ex) {
            audit.record(null, "LOGIN_FAILED", "USER", null, Map.of("email", email));
            throw ApiException.unauthorized("Invalid email or password");
        }
        User user = users.findByEmailIgnoreCase(email)
                .orElseThrow(() -> ApiException.unauthorized("Invalid email or password"));
        if (!user.enabled) {
            throw ApiException.forbidden("This account is disabled. Contact an administrator.");
        }
        audit.record(user.id, "USER_LOGIN", "USER", user.id.toString(), Map.of());
        return issueTokens(user);
    }

    /** Rotates the refresh token. Reuse of a revoked token revokes the whole family. */
    @Transactional
    public AuthResponse refresh(String rawRefreshToken) {
        RefreshToken stored = refreshTokens.findByTokenHash(jwtService.hash(rawRefreshToken))
                .orElseThrow(() -> ApiException.unauthorized("Invalid refresh token"));
        if (stored.revoked) {
            revoker.revokeAll(stored.userId);
            audit.record(stored.userId, "REFRESH_TOKEN_REUSE_DETECTED", "USER", stored.userId.toString(), Map.of());
            throw ApiException.unauthorized("Refresh token is no longer valid. Please sign in again.");
        }
        if (stored.expiresAt.isBefore(Instant.now())) {
            stored.revoked = true;
            throw ApiException.unauthorized("Refresh token expired. Please sign in again.");
        }
        User user = users.findById(stored.userId).orElseThrow(() -> ApiException.unauthorized("Account not found"));
        if (!user.enabled) {
            throw ApiException.forbidden("This account is disabled");
        }
        AuthResponse response = issueTokens(user);
        RefreshToken replacement = refreshTokens.findByTokenHash(jwtService.hash(response.refreshToken())).orElseThrow();
        stored.revoked = true;
        stored.replacedBy = replacement.id;
        refreshTokens.save(stored);
        return response;
    }

    @Transactional
    public void logout(String rawRefreshToken) {
        refreshTokens.findByTokenHash(jwtService.hash(rawRefreshToken)).ifPresent(token -> {
            token.revoked = true;
            refreshTokens.save(token);
            audit.record(token.userId, "USER_LOGOUT", "USER", token.userId.toString(), Map.of());
        });
    }

    private AuthResponse issueTokens(User user) {
        String access = jwtService.createAccessToken(user.id, user.email,
                user.roles.stream().map(r -> r.name).toList());
        String rawRefresh = jwtService.createRefreshToken();
        RefreshToken token = new RefreshToken();
        token.userId = user.id;
        token.tokenHash = jwtService.hash(rawRefresh);
        token.expiresAt = jwtService.refreshExpiry();
        refreshTokens.save(token);
        return new AuthResponse(access, rawRefresh, "Bearer", jwtService.accessTtlSeconds(), toMe(user));
    }

    public UserMe toMe(User user) {
        return new UserMe(user.id, user.email, user.fullName,
                user.roles.stream().map(r -> r.name).sorted().toList(), user.enabled, user.createdAt);
    }

    public UserMe me(UUID userId) {
        User user = users.findById(userId).orElseThrow(() -> ApiException.notFound("User not found"));
        return toMe(user);
    }
}
