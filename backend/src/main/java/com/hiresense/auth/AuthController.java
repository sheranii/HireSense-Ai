package com.hiresense.auth;

import com.hiresense.auth.dto.AuthDtos.AuthResponse;
import com.hiresense.auth.dto.AuthDtos.LoginRequest;
import com.hiresense.auth.dto.AuthDtos.LogoutRequest;
import com.hiresense.auth.dto.AuthDtos.RefreshRequest;
import com.hiresense.auth.dto.AuthDtos.RegisterRequest;
import com.hiresense.auth.dto.AuthDtos.UserMe;
import com.hiresense.common.ApiResponse;
import com.hiresense.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Authentication")
public class AuthController {
    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/register")
    @Operation(summary = "Register a candidate or recruiter account")
    public ResponseEntity<ApiResponse<AuthResponse>> register(@Valid @RequestBody RegisterRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Account created", authService.register(request)));
    }

    @PostMapping("/login")
    @Operation(summary = "Sign in and receive access and refresh tokens")
    public ApiResponse<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
        return ApiResponse.ok("Signed in", authService.login(request));
    }

    @PostMapping("/refresh")
    @Operation(summary = "Rotate a refresh token and get a new access token")
    public ApiResponse<AuthResponse> refresh(@Valid @RequestBody RefreshRequest request) {
        return ApiResponse.ok("Token refreshed", authService.refresh(request.refreshToken()));
    }

    @PostMapping("/logout")
    @Operation(summary = "Revoke a refresh token")
    public ApiResponse<Void> logout(@Valid @RequestBody LogoutRequest request) {
        authService.logout(request.refreshToken());
        return ApiResponse.ok("Signed out", null);
    }

    @GetMapping("/me")
    @Operation(summary = "Current authenticated user")
    public ApiResponse<UserMe> me(@AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.ok(authService.me(principal.getId()));
    }
}
