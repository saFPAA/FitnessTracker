package com.Author.Fitness.Auth;

import com.Author.Fitness.Auth.dto.AuthResponse;
import com.Author.Fitness.Auth.dto.EmailCodeRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import com.Author.Fitness.Auth.dto.LoginRequest;
import com.Author.Fitness.Auth.dto.RefreshRequest;
import com.Author.Fitness.Auth.dto.RegistrationResponse;
import com.Author.Fitness.Security.ClientIpResolver;
import com.Author.Fitness.User.dto.CreateUserRequest;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.Author.Fitness.Auth.dto.VerifyEmailRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;
import com.Author.Fitness.Auth.dto.ResendVerificationRequest;
import com.Author.Fitness.Auth.dto.ForgotPasswordRequest;
import com.Author.Fitness.Auth.dto.ResetPasswordRequest;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/auth")
public class AuthController {

    private final ClientIpResolver clientIpResolver;
    private final AuthService service;
    private final EmailVerificationService emailVerificationService;
    private final PasswordResetService passwordResetService;

    @PostMapping("/register")
    public RegistrationResponse register(
            @Valid @RequestBody CreateUserRequest request,
            HttpServletRequest httpRequest
    ) {
        return service.register(request, clientIpResolver.resolve(httpRequest));
    }

    @PostMapping("/login")
    public AuthResponse login(
            @Valid @RequestBody LoginRequest request,
            HttpServletRequest httpRequest
    ) {
        String clientIp = clientIpResolver.resolve(httpRequest);
        return service.login(request, clientIp);
    }

    @PostMapping("/demo")
    public ResponseEntity<AuthResponse> loginDemo(
            HttpServletRequest request
    ) {
        String clientIp = clientIpResolver.resolve(request);

        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(service.loginDemo(clientIp));
    }

    @PostMapping("/refresh")
    public AuthResponse refresh(@Valid @RequestBody RefreshRequest request){
        return service.refresh(request);
    }

    @PostMapping("/logout")
    public void logout(@Valid @RequestBody RefreshRequest request){
        service.logout(request);
    }

    @PostMapping("/verify-email")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void verifyEmail(@Valid @RequestBody VerifyEmailRequest request) {
        emailVerificationService.verify(request.token());
    }

    @PostMapping("/verify-email-code")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void verifyEmailCode(@Valid @RequestBody EmailCodeRequest request) {
        emailVerificationService.verifyCode(request.email(), request.code());
    }

    @PostMapping("/resend-verification")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void resendVerification(
            @Valid @RequestBody ResendVerificationRequest request,
            HttpServletRequest httpRequest
    ) {
        emailVerificationService.resend(
                request.email(),
                clientIpResolver.resolve(httpRequest)
        );
    }

    @PostMapping("/forgot-password")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void forgotPassword(
            @Valid @RequestBody ForgotPasswordRequest request,
            HttpServletRequest httpRequest
    ) {
        passwordResetService.requestReset(
                request.email(),
                clientIpResolver.resolve(httpRequest)
        );
    }

    public record ResetTokenResponse(String token) {}

    @PostMapping("/verify-reset-code")
    public ResponseEntity<ResetTokenResponse> verifyResetCode(@Valid @RequestBody EmailCodeRequest request) {
        String token = passwordResetService.verifyCode(request.email(), request.code());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new ResetTokenResponse(token));
    }

    @PostMapping("/reset-password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        passwordResetService.reset(request.token(), request.newPassword());
    }
}
