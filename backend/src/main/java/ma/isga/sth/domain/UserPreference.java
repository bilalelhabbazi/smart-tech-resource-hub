package ma.isga.sth.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.HashSet;
import java.util.Set;

@Entity
@Table(name = "user_preferences")
@Getter @Setter @NoArgsConstructor
public class UserPreference {
    @Id
    @Column(name = "user_id")
    private Long userId;

    @Enumerated(EnumType.STRING)
    private Enums.Level level;

    private String goals;

    /** Slug du métier visé (feuille « Métiers » du catalogue). */
    private String career;

    @Column(name = "onboarding_done")
    private boolean onboardingDone;

    @Column(name = "tracking_opt_in")
    private boolean trackingOptIn = true;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "user_preferred_languages", joinColumns = @JoinColumn(name = "user_id"))
    @Column(name = "language")
    private Set<String> languages = new HashSet<>();

    @ManyToMany(fetch = FetchType.EAGER)
    @JoinTable(name = "user_preferred_technologies",
            joinColumns = @JoinColumn(name = "user_id"),
            inverseJoinColumns = @JoinColumn(name = "technology_id"))
    private Set<Technology> technologies = new HashSet<>();
}
