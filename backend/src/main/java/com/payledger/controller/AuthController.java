package com.payledger.controller;

import com.payledger.dto.request.LoginRequest;
import com.payledger.dto.request.RefreshRequest;
import com.payledger.dto.request.RegisterRequest;
import com.payledger.dto.response.AuthResponse;
import com.payledger.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
@Tag(name = "Authentication", description = "Endpoints for user registration, login, logout, and token rotation.")
public class AuthController {

    private final AuthService authService;

    @PostMapping("/register")
    @Operation(summary = "Register a new user", description = "Creates a new user profile and automatically provisions a wallet in ACTIVE state with a 0.00 balance.")
    @ApiResponse(responseCode = "201", description = "User successfully registered.")
    @ApiResponse(responseCode = "400", description = "Invalid validation inputs.")
    @ApiResponse(responseCode = "401", description = "Email already exists/registered.")
    public ResponseEntity<Void> register(@Valid @RequestBody RegisterRequest request) {
        authService.register(request);
        return ResponseEntity.status(HttpStatus.CREATED).build();
    }

    @PostMapping("/login")
    @Operation(summary = "Login and obtain JWT tokens", description = "Validates user credentials. Returns a short-lived access token and a long-lived refresh token.")
    @ApiResponse(responseCode = "200", description = "Successfully logged in and generated tokens.")
    @ApiResponse(responseCode = "401", description = "Invalid email or password.")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
        AuthResponse response = authService.login(request);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/refresh")
    @Operation(summary = "Rotate refresh token", description = "Exchanges a valid, non-revoked refresh token for a new access token and a rotated refresh token.")
    @ApiResponse(responseCode = "200", description = "Token successfully rotated.")
    @ApiResponse(responseCode = "401", description = "Invalid, expired, or reused refresh token.")
    public ResponseEntity<AuthResponse> refresh(@Valid @RequestBody RefreshRequest request) {
        AuthResponse response = authService.refresh(request.getRefreshToken());
        return ResponseEntity.ok(response);
    }

    @PostMapping("/logout")
    @Operation(summary = "Logout user", description = "Revokes the supplied refresh token so it cannot be used again.")
    @ApiResponse(responseCode = "200", description = "Successfully logged out.")
    public ResponseEntity<Void> logout(@Valid @RequestBody RefreshRequest request) {
        authService.logout(request.getRefreshToken());
        return ResponseEntity.ok().build();
    }
}
