package ma.isga.sth.connector;

import ma.isga.sth.domain.Source;
import ma.isga.sth.dto.ResourceDtos.ResourceUpsert;

import java.util.List;

/**
 * Connecteur vers une API officielle. Il ne récupère que les métadonnées autorisées
 * (titre, description, URL, auteur, date, tags, langue, identifiant source) — jamais le contenu lui-même.
 */
public interface Connector {
    /** Identifiant stocké dans {@code sources.connector}. */
    String key();

    List<ResourceUpsert> fetch(Source source, int limit);
}
