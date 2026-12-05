package ma.isga.sth.dto;

import jakarta.validation.constraints.Size;
import ma.isga.sth.domain.Enums;

import java.time.Instant;
import java.util.List;
import java.util.Set;

public final class UserDtos {
    private UserDtos() {}

    public record Preferences(Enums.Level level, Set<String> technologies, Set<String> languages,
                              @Size(max = 2000) String goals, boolean onboardingDone, boolean trackingOptIn,
                              @Size(max = 140) String career) {}

    public record ProfileUpdate(@Size(min = 1, max = 120) String displayName) {}

    public record HistoryItem(Long eventId, String type, ResourceDtos.ResourceCard resource, Instant at) {}

    public record MyData(AuthDtos.UserDto user, Preferences preferences, long favorites, long ratings,
                         long events, List<String> retentionNotes) {}
}
