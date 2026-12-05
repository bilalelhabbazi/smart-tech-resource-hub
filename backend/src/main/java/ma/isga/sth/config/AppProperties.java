package ma.isga.sth.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

@ConfigurationProperties(prefix = "app")
public record AppProperties(
        Jwt jwt,
        List<String> corsOrigins,
        Admin admin,
        Seed seed,
        Kafka kafka,
        Ml ml,
        Connectors connectors,
        RateLimit rateLimit,
        Privacy privacy
) {
    public record Jwt(String secret, long expirationMinutes) {}
    public record Admin(String email, String password) {}
    public record Seed(boolean enabled) {}
    public record Kafka(boolean enabled, String eventsTopic, String ingestionTopic) {}
    public record Ml(String url, String internalToken, int timeoutMs, int minInteractionsCollab, int minUsersCollab) {}
    public record Connectors(String githubToken, String youtubeApiKey) {}
    public record RateLimit(int authPerMinute, int eventsPerMinute) {}
    public record Privacy(int eventRetentionDays) {}
}
