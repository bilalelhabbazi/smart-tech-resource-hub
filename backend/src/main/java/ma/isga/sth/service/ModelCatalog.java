package ma.isga.sth.service;

import ma.isga.sth.domain.Enums.RecoSlot;
import ma.isga.sth.dto.RecoDtos.ModelCatalogEntry;

import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static ma.isga.sth.domain.Enums.RecoSlot.*;

/** Familles de modèles supportées (§5.1) et compatibilité avec les types de listes. */
public final class ModelCatalog {
    private ModelCatalog() {}

    public record Spec(String name, String label, String family, boolean needsTraining, boolean collaborative,
                       boolean servedByMl, Set<RecoSlot> slots) {}

    public static final Map<String, Spec> MODELS = Map.of(
            "content", new Spec("content", "Content-Based (TF-IDF)", "content", true, false, true,
                    EnumSet.of(FOR_YOU, SIMILAR, BY_TECHNOLOGY)),
            "item_cf", new Spec("item_cf", "Collaborative Filtering (item-kNN)", "collaborative", true, true, true,
                    EnumSet.of(FOR_YOU, SIMILAR)),
            "als", new Spec("als", "Implicit Feedback — ALS", "implicit", true, true, true,
                    EnumSet.of(FOR_YOU)),
            "hybrid", new Spec("hybrid", "Hybride (contenu + collaboratif + popularité)", "hybrid", true, false, true,
                    EnumSet.of(FOR_YOU, SIMILAR, BY_TECHNOLOGY)),
            "popularity", new Spec("popularity", "Popularité pondérée", "popularity", false, false, true,
                    EnumSet.of(FOR_YOU, POPULAR, BY_TECHNOLOGY)),
            "trending", new Spec("trending", "Tendances (accélération récente)", "popularity", false, false, true,
                    EnumSet.of(TRENDING, POPULAR)),
            "recency", new Spec("recency", "Nouveautés", "rule", false, false, false, EnumSet.of(NEW)),
            "progress", new Spec("progress", "Continuer (progression)", "rule", false, false, false, EnumSet.of(CONTINUE)));

    public static Spec get(String name) {
        Spec s = MODELS.get(name);
        if (s == null) throw ApiException.badRequest("Modèle inconnu : " + name);
        return s;
    }

    public static List<ModelCatalogEntry> entries(boolean collabDataSufficient) {
        return MODELS.values().stream()
                .sorted((a, b) -> a.name().compareTo(b.name()))
                .map(s -> new ModelCatalogEntry(s.name(), s.label(), s.family(), s.needsTraining(),
                        s.slots().stream().map(Enum::name).sorted().toList(), !s.collaborative() || collabDataSufficient))
                .toList();
    }
}
