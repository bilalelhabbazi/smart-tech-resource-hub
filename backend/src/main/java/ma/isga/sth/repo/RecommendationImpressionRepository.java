package ma.isga.sth.repo;

import ma.isga.sth.domain.RecommendationImpression;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RecommendationImpressionRepository extends JpaRepository<RecommendationImpression, Long> {
    Optional<RecommendationImpression> findByRequestId(UUID requestId);

    /** CTR par slot / modèle : [slot, modèle, version, nb listes, nb items affichés, nb clics]. */
    @Query(value = """
            with imp as (
                select slot, model_name, coalesce(model_version, '-') as v, count(*) as lists,
                       sum(array_length(string_to_array(resource_ids, ','), 1)) as items,
                       avg(latency_ms) as latency, sum(case when fallback then 1 else 0 end) as fallbacks
                from recommendation_impressions where created_at >= :since group by 1, 2, 3),
            clk as (
                select i.slot, i.model_name, coalesce(i.model_version, '-') as v, count(*) as clicks
                from recommendation_clicks c join recommendation_impressions i on i.request_id = c.request_id
                where i.created_at >= :since group by 1, 2, 3)
            select imp.slot, imp.model_name, imp.v, imp.lists, imp.items, coalesce(clk.clicks, 0) as clicks,
                   imp.latency, imp.fallbacks
            from imp left join clk on clk.slot = imp.slot and clk.model_name = imp.model_name and clk.v = imp.v
            order by imp.lists desc
            """, nativeQuery = true)
    List<Object[]> ctrBySlotAndModel(Instant since);
}
