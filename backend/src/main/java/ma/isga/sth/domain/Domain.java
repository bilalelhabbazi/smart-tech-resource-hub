package ma.isga.sth.domain;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Domaine principal du catalogue (feuille « Domaines_Technologies » + « Fondamentaux »). */
@Entity
@Table(name = "domains")
@Getter @Setter @NoArgsConstructor
public class Domain {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String name;

    @Column(nullable = false, unique = true)
    private String slug;

    private String description;

    @Column(nullable = false)
    private String kind = "DOMAIN";

    private int position;
}
