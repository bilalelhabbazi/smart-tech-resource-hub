package ma.isga.sth.repo;

import ma.isga.sth.domain.Enums;
import ma.isga.sth.domain.Resource;
import ma.isga.sth.domain.Source;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ResourceRepository extends JpaRepository<Resource, Long>, JpaSpecificationExecutor<Resource> {

    Optional<Resource> findByCanonicalUrl(String canonicalUrl);

    Optional<Resource> findBySourceAndExternalId(Source source, String externalId);

    @EntityGraph(attributePaths = {"technologies", "tags", "category", "source"})
    @Query("select r from Resource r where r.id = :id")
    Optional<Resource> findDetailedById(Long id);

    @EntityGraph(attributePaths = {"technologies", "category", "source"})
    @Query("select r from Resource r where r.id in :ids")
    List<Resource> findAllDetailedByIdIn(Collection<Long> ids);

    @Query("select r from Resource r where r.status = :status order by r.collectedAt desc, r.publishedAt desc nulls last, r.id desc")
    List<Resource> findNewest(Enums.ResourceStatus status, Pageable pageable);

    @Query("select r from Resource r where r.status = :status and (r.lastCheckedAt is null or r.lastCheckedAt < :before) order by r.lastCheckedAt asc nulls first")
    List<Resource> findToCheck(Enums.ResourceStatus status, Instant before, Pageable pageable);

    long countByStatus(Enums.ResourceStatus status);

    long countByResourceTypeAndEmbedUrlIsNotNull(Enums.ResourceType type);

    long countByResourceType(Enums.ResourceType type);

    @Query("select r.resourceType, count(r) from Resource r group by r.resourceType")
    List<Object[]> countByType();

    @Query("select r.status, count(r) from Resource r group by r.status")
    List<Object[]> countByStatusGrouped();

    @Query("select r.licenseStatus, count(r) from Resource r group by r.licenseStatus")
    List<Object[]> countByLicenseStatus();

    @Query("select count(r) from Resource r where r.description is null or length(trim(r.description)) < 20")
    long countMissingDescription();

    @Query("select count(r) from Resource r where r.technologies is empty")
    long countWithoutTechnology();

    /** Ressources similaires simples (même technologie) — repli si le service ML est indisponible. */
    @Query("""
            select distinct r from Resource r join r.technologies t
            where r.status = :status and r.id <> :resourceId and t.id in :techIds
            """)
    List<Resource> findSharingTechnologies(Enums.ResourceStatus status, Long resourceId, Collection<Long> techIds, Pageable pageable);

    @Query("""
            select distinct r from Resource r join r.technologies t
            where r.status = :status and t.slug = :slug
            """)
    List<Resource> findByTechnologySlug(Enums.ResourceStatus status, String slug, Pageable pageable);
}
