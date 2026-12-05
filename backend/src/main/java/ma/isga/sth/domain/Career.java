package ma.isga.sth.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Métier (feuille « Métiers ») : mission, compétences clés et sous-domaines recommandés. */
@Entity
@Table(name = "careers")
@Getter @Setter @NoArgsConstructor
public class Career {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String name;

    @Column(nullable = false, unique = true)
    private String slug;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "domain_id")
    private Domain domain;

    private String area;
    private String mission;
    private String skills;
    /** Technologies séparées par des virgules. */
    private String technologies;
    /** Noms de sous-domaines séparés par « | ». */
    private String subdomains;

    @Column(name = "level_hint")
    private String levelHint;

    private int position;
}
