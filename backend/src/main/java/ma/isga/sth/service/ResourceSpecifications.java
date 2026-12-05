package ma.isga.sth.service;

import jakarta.persistence.criteria.*;
import ma.isga.sth.domain.*;
import ma.isga.sth.dto.ResourceDtos.SearchQuery;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Recherche plein texte (PostgreSQL to_tsvector/plainto_tsquery) + filtres combinables. */
public final class ResourceSpecifications {
    private ResourceSpecifications() {}

    public static Specification<Resource> search(SearchQuery q, Enums.ResourceStatus status) {
        return (root, query, cb) -> {
            List<Predicate> ps = new ArrayList<>();
            if (status != null) ps.add(cb.equal(root.get("status"), status));

            if (q.q() != null && !q.q().isBlank()) {
                String text = q.q().trim();
                Expression<String> doc = cb.concat(cb.concat(root.<String>get("title"), " "),
                        cb.coalesce(root.<String>get("description"), ""));
                Predicate fts = cb.isTrue(cb.function("fts_match", Boolean.class, doc, cb.literal(text)));
                // Correspondance partielle (préfixes, fautes légères) en complément du plein texte
                String like = "%" + text.toLowerCase(Locale.ROOT).replace("%", "\\%").replace("_", "\\_") + "%";
                Predicate partial = cb.like(cb.lower(root.<String>get("title")), like, '\\');
                Subquery<Long> techSq = query.subquery(Long.class);
                Root<Resource> r2 = techSq.from(Resource.class);
                Join<Resource, Technology> t2 = r2.join("technologies");
                techSq.select(r2.get("id")).where(cb.equal(r2.get("id"), root.get("id")),
                        cb.like(cb.lower(t2.<String>get("name")), like, '\\'));
                ps.add(cb.or(fts, partial, cb.exists(techSq)));
            }
            if (q.type() != null) ps.add(cb.equal(root.get("resourceType"), q.type()));
            if (q.level() != null) ps.add(cb.equal(root.get("level"), q.level()));
            if (q.language() != null && !q.language().isBlank()) ps.add(cb.equal(root.get("language"), q.language()));
            if (q.maxDuration() != null) ps.add(cb.le(root.<Integer>get("estimatedDuration"), q.maxDuration()));
            if (q.publishedAfter() != null) ps.add(cb.greaterThanOrEqualTo(root.<java.time.LocalDate>get("publishedAt"), q.publishedAfter()));
            if (q.category() != null && !q.category().isBlank()) {
                Join<Resource, Category> c = root.join("category", JoinType.LEFT);
                ps.add(cb.or(cb.equal(c.get("slug"), q.category()), cb.equal(cb.lower(c.<String>get("name")), q.category().toLowerCase(Locale.ROOT))));
            }
            if (q.domain() != null && !q.domain().isBlank()) {
                Join<Resource, Category> cd = root.join("category", JoinType.LEFT);
                Join<Category, ma.isga.sth.domain.Domain> d = cd.join("domain", JoinType.LEFT);
                ps.add(cb.or(cb.equal(d.get("slug"), q.domain()), cb.equal(cb.lower(d.<String>get("name")), q.domain().toLowerCase(Locale.ROOT))));
            }
            if (q.source() != null && !q.source().isBlank()) {
                Join<Resource, Source> s = root.join("source", JoinType.LEFT);
                ps.add(cb.equal(cb.lower(s.<String>get("name")), q.source().toLowerCase(Locale.ROOT)));
            }
            if (q.technology() != null && !q.technology().isBlank()) {
                Subquery<Long> sq = query.subquery(Long.class);
                Root<Resource> r3 = sq.from(Resource.class);
                Join<Resource, Technology> t3 = r3.join("technologies");
                String tech = q.technology().toLowerCase(Locale.ROOT);
                sq.select(r3.get("id")).where(cb.equal(r3.get("id"), root.get("id")),
                        cb.or(cb.equal(t3.get("slug"), tech), cb.equal(cb.lower(t3.<String>get("name")), tech)));
                ps.add(cb.exists(sq));
            }
            return cb.and(ps.toArray(Predicate[]::new));
        };
    }
}
