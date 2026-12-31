package com.springBoot.ecommerce.catalog;

import com.springBoot.ecommerce.payload.*;
import java.time.Duration;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.cache.*;
import org.springframework.cache.annotation.*;
import org.springframework.cache.interceptor.*;
import org.springframework.context.annotation.*;
import org.springframework.data.redis.cache.*;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.serializer.*;

@Configuration
@EnableCaching(order=10)
@ConditionalOnProperty(name="shop.redis",havingValue="true")
public class CatalogCache implements CachingConfigurer {
    private RedisCacheConfiguration config(Class<?> type, int seconds) {
        return RedisCacheConfiguration.defaultCacheConfig().prefixCacheNameWith("shop:v1:")
                .disableCachingNullValues().entryTtl(Duration.ofSeconds(seconds))
                .serializeValuesWith(RedisSerializationContext.SerializationPair.fromSerializer(
                        new JacksonJsonRedisSerializer<>(type)));
    }

    @Bean
    CacheManager catalogManager(RedisConnectionFactory connection) {
        var pages = config(ProductResponse.class,45);
        var writer = RedisCacheWriter.create(connection, options -> options.immediateWrites().batchStrategy(BatchStrategies.scan(100)));
        return RedisCacheManager.builder(writer).enableStatistics().withInitialCacheConfigurations(Map.of(
                "product",config(ProductDTO.class,30), "getAllCategories",config(CategoryResponse.class,180),
                "getAllProducts",pages,"getProductsByCategory",pages,"getProductsByKeyword",pages))
                .transactionAware().disableCreateOnMissingCache().build();
    }

    @Override
    public CacheErrorHandler errorHandler() {
        return new CacheErrorHandler() {
            private void fallback(Cache cache) {
                org.slf4j.LoggerFactory.getLogger(CatalogCache.class).warn("cache_unavailable cache={}",cache.getName());
            }
            public void handleCacheGetError(RuntimeException e,Cache c,Object key) { fallback(c); }
            public void handleCachePutError(RuntimeException e,Cache c,Object key,Object value) { fallback(c); }
            public void handleCacheEvictError(RuntimeException e,Cache c,Object key) { fallback(c); }
            public void handleCacheClearError(RuntimeException e,Cache c) { fallback(c); }
        };
    }
}
