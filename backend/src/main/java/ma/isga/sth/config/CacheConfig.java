package ma.isga.sth.config;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import ma.isga.sth.dto.AdminDtos;
import ma.isga.sth.dto.ContentDtos;
import ma.isga.sth.dto.RecoDtos;
import ma.isga.sth.dto.ResourceDtos;
import ma.isga.sth.dto.TaxonomyDtos;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.Cache;
import org.springframework.cache.annotation.CachingConfigurer;
import org.springframework.cache.interceptor.CacheErrorHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.serializer.Jackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext;

import java.time.Duration;
import java.util.Map;

/**
 * Cache Redis : fiches ressources, taxonomie, listes non personnalisées et tableau de bord.
 * Un sérialiseur JSON typé par cache (pas de typage polymorphe global) ; le cache est reconstructible
 * et une panne Redis ne casse jamais l'API (voir {@link #errorHandler()}).
 */
@Configuration
public class CacheConfig implements CachingConfigurer {
    private static final Logger log = LoggerFactory.getLogger(CacheConfig.class);

    public static final String RESOURCE = "resource";
    public static final String TAXONOMY = "taxonomy";
    public static final String RECO_GLOBAL = "reco-global";
    public static final String STATS = "admin-stats";
    public static final String READER = "reader";
    public static final String REPO_VIEW = "repo-view";
    public static final String REPO_CONTENT = "repo-content";

    @Bean
    public RedisCacheManager cacheManager(RedisConnectionFactory cf) {
        ObjectMapper om = new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
                .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
        RedisCacheConfiguration base = RedisCacheConfiguration.defaultCacheConfig()
                .disableCachingNullValues()
                .prefixCacheNameWith("sth:");
        return RedisCacheManager.builder(cf)
                .cacheDefaults(base.entryTtl(Duration.ofMinutes(10)))
                .withInitialCacheConfigurations(Map.of(
                        RESOURCE, typed(base, om, ResourceDtos.ResourceDetail.class, Duration.ofMinutes(30)),
                        TAXONOMY, typed(base, om, TaxonomyDtos.Taxonomy.class, Duration.ofHours(1)),
                        RECO_GLOBAL, typed(base, om, RecoDtos.MlRecommendResponse.class, Duration.ofMinutes(5)),
                        STATS, typed(base, om, AdminDtos.Dashboard.class, Duration.ofMinutes(2)),
                        READER, typed(base, om, ContentDtos.ReaderPage.class, Duration.ofHours(24)),
                        REPO_VIEW, typed(base, om, ContentDtos.RepoView.class, Duration.ofHours(1)),
                        REPO_CONTENT, typed(base, om, ContentDtos.RepoContent.class, Duration.ofHours(1))))
                .disableCreateOnMissingCache()
                .build();
    }

    private static <T> RedisCacheConfiguration typed(RedisCacheConfiguration base, ObjectMapper om, Class<T> type, Duration ttl) {
        return base.entryTtl(ttl).serializeValuesWith(
                RedisSerializationContext.SerializationPair.fromSerializer(new Jackson2JsonRedisSerializer<>(om, type)));
    }

    @Override
    public CacheErrorHandler errorHandler() {
        return new CacheErrorHandler() {
            @Override public void handleCacheGetError(RuntimeException e, Cache c, Object k) { warn("get", c, e); }
            @Override public void handleCachePutError(RuntimeException e, Cache c, Object k, Object v) { warn("put", c, e); }
            @Override public void handleCacheEvictError(RuntimeException e, Cache c, Object k) { warn("evict", c, e); }
            @Override public void handleCacheClearError(RuntimeException e, Cache c) { warn("clear", c, e); }
        };
    }

    private static void warn(String op, Cache c, RuntimeException e) {
        log.warn("Cache {} {} indisponible : {}", op, c.getName(), e.getMessage());
    }
}
