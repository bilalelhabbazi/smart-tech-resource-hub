package ma.isga.sth.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Optional;

public final class CurrentUser {
    private CurrentUser() {}

    public static Optional<AuthUser> get() {
        Authentication a = SecurityContextHolder.getContext().getAuthentication();
        if (a != null && a.getPrincipal() instanceof AuthUser u && u.id() != null && u.id() > 0) {
            return Optional.of(u);
        }
        return Optional.empty();
    }

    public static AuthUser require() {
        return get().orElseThrow(() -> new ma.isga.sth.service.ApiException(org.springframework.http.HttpStatus.UNAUTHORIZED, "Authentification requise"));
    }

    public static Optional<Long> id() {
        return get().map(AuthUser::id);
    }
}
