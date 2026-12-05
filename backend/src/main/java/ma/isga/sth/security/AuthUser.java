package ma.isga.sth.security;

/** Principal authentifié extrait du JWT (pas d'accès base à chaque requête). */
public record AuthUser(Long id, String email, String role) {
    public boolean isAdmin() {
        return "ADMIN".equals(role);
    }
}
