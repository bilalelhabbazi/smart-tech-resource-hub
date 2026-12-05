package ma.isga.sth.service;

import ma.isga.sth.domain.PasswordResetToken;
import ma.isga.sth.domain.Role;
import ma.isga.sth.domain.User;
import ma.isga.sth.dto.AuthDtos.*;
import ma.isga.sth.repo.PasswordResetTokenRepository;
import ma.isga.sth.repo.RoleRepository;
import ma.isga.sth.repo.UserPreferenceRepository;
import ma.isga.sth.repo.UserRepository;
import ma.isga.sth.security.JwtService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;

@Service
public class AuthService {
    private static final Logger log = LoggerFactory.getLogger(AuthService.class);
    private final UserRepository users;
    private final RoleRepository roles;
    private final UserPreferenceRepository prefs;
    private final PasswordResetTokenRepository resetTokens;
    private final PasswordEncoder encoder;
    private final JwtService jwt;
    private final SecureRandom random = new SecureRandom();

    public AuthService(UserRepository users, RoleRepository roles, UserPreferenceRepository prefs,
                       PasswordResetTokenRepository resetTokens, PasswordEncoder encoder, JwtService jwt) {
        this.users = users;
        this.roles = roles;
        this.prefs = prefs;
        this.resetTokens = resetTokens;
        this.encoder = encoder;
        this.jwt = jwt;
    }

    @Transactional
    public AuthResponse register(RegisterRequest req) {
        String email = req.email().trim().toLowerCase(Locale.ROOT);
        if (users.existsByEmailIgnoreCase(email)) {
            throw ApiException.conflict("Un compte existe déjà avec cet email");
        }
        User u = new User();
        u.setEmail(email);
        u.setDisplayName(req.displayName().trim());
        u.setPasswordHash(encoder.encode(req.password()));
        u.setRole(roles.findByName(Role.USER).orElseThrow());
        u.setLastLoginAt(Instant.now());
        users.save(u);
        return toResponse(u);
    }

    @Transactional
    public AuthResponse login(LoginRequest req) {
        User u = users.findByEmailIgnoreCase(req.email().trim())
                .filter(User::isEnabled)
                .filter(x -> encoder.matches(req.password(), x.getPasswordHash()))
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Identifiants invalides"));
        u.setLastLoginAt(Instant.now());
        return toResponse(u);
    }

    /**
     * Génère un jeton de réinitialisation à usage unique (30 min). L'envoi d'email n'est pas configuré
     * dans le prototype : le lien est journalisé côté serveur. Réponse identique que le compte existe ou non.
     */
    @Transactional
    public void forgotPassword(ForgotPasswordRequest req) {
        users.findByEmailIgnoreCase(req.email().trim()).ifPresent(u -> {
            byte[] raw = new byte[32];
            random.nextBytes(raw);
            String token = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
            PasswordResetToken t = new PasswordResetToken();
            t.setUser(u);
            t.setTokenHash(sha256(token));
            t.setExpiresAt(Instant.now().plus(30, ChronoUnit.MINUTES));
            resetTokens.save(t);
            log.info("Lien de réinitialisation pour l'utilisateur {} : /reset-password?token={}", u.getId(), token);
        });
    }

    @Transactional
    public void resetPassword(ResetPasswordRequest req) {
        PasswordResetToken t = resetTokens.findByTokenHashAndUsedFalse(sha256(req.token()))
                .filter(x -> x.getExpiresAt().isAfter(Instant.now()))
                .orElseThrow(() -> ApiException.badRequest("Jeton invalide ou expiré"));
        t.setUsed(true);
        t.getUser().setPasswordHash(encoder.encode(req.newPassword()));
    }

    @Transactional
    public void changePassword(Long userId, ChangePasswordRequest req) {
        User u = users.findById(userId).orElseThrow(() -> ApiException.notFound("Utilisateur"));
        if (!encoder.matches(req.currentPassword(), u.getPasswordHash())) {
            throw ApiException.badRequest("Mot de passe actuel incorrect");
        }
        u.setPasswordHash(encoder.encode(req.newPassword()));
    }

    public AuthResponse toResponse(User u) {
        return new AuthResponse(jwt.issue(u), jwt.expiresInSeconds(), toDto(u));
    }

    public UserDto toDto(User u) {
        boolean onboarded = prefs.findById(u.getId()).map(p -> p.isOnboardingDone()).orElse(false);
        return new UserDto(u.getId(), u.getEmail(), u.getDisplayName(), u.getRole().getName(), onboarded);
    }

    static String sha256(String s) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
