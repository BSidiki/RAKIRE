package com.rakire.graphql;

import com.rakire.auth.AuthService;
import com.rakire.auth.OtpRequestResult;
import com.rakire.auth.OtpService;
import com.rakire.auth.RegistrationInput;
import com.rakire.domain.user.User;
import com.rakire.security.TokenService;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.ContextValue;
import org.springframework.graphql.data.method.annotation.MutationMapping;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Controller;

import java.time.Instant;
import java.util.UUID;

@Controller
public class AuthController {

    /** Type GraphQL AuthPayload ; "me" est résolu comme le type Me (voir MeController). */
    public record AuthPayload(String accessToken, String refreshToken, Instant expiresAt,
                              User me, boolean isNewUser) {}

    private final OtpService otpService;
    private final AuthService authService;
    private final TokenService tokenService;

    public AuthController(OtpService otpService, AuthService authService, TokenService tokenService) {
        this.otpService = otpService;
        this.authService = authService;
        this.tokenService = tokenService;
    }

    @MutationMapping
    public OtpRequestResult requestOtp(@Argument String phone,
                                       @ContextValue(name = RequestContextInterceptor.CLIENT_IP, required = false) String clientIp) {
        return otpService.requestOtp(phone, clientIp);
    }

    @MutationMapping
    public AuthPayload verifyOtp(@Argument String phone, @Argument String code,
                                 @Argument RegistrationInput registration,
                                 @ContextValue(name = RequestContextInterceptor.USER_AGENT, required = false) String userAgent,
                                 @ContextValue(name = RequestContextInterceptor.CLIENT_IP, required = false) String clientIp) {
        AuthService.AuthResult r = authService.verifyOtp(phone, code, registration, userAgent, clientIp);
        return new AuthPayload(r.tokens().accessToken(), r.tokens().refreshToken(),
                r.tokens().accessExpiresAt(), r.user(), r.newUser());
    }

    @MutationMapping
    public AuthPayload refreshToken(@Argument String refreshToken,
                                    @ContextValue(name = RequestContextInterceptor.USER_AGENT, required = false) String userAgent) {
        TokenService.RefreshResult r = tokenService.refresh(refreshToken, userAgent);
        return new AuthPayload(r.tokens().accessToken(), r.tokens().refreshToken(),
                r.tokens().accessExpiresAt(), r.user(), false);
    }

    @MutationMapping
    @PreAuthorize("isAuthenticated()")
    public boolean logout(@AuthenticationPrincipal Jwt jwt) {
        tokenService.logout(UUID.fromString(jwt.getClaimAsString("sid")));
        return true;
    }
}
