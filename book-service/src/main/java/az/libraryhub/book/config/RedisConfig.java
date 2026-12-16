package az.libraryhub.book.config;

import az.libraryhub.book.config.properties.BookCacheProperties;
import az.libraryhub.book.model.response.BookResponse;
import org.springframework.cache.annotation.CachingConfigurer;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.interceptor.CacheErrorHandler;
import org.springframework.cache.interceptor.LoggingCacheErrorHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.cache.RedisCacheWriter;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.serializer.JacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext;
import org.springframework.data.redis.serializer.StringRedisSerializer;

// Wrap transactional methods so normal evictions run after commit.
@EnableCaching(order = 0)
@Configuration
public class RedisConfig implements CachingConfigurer {
    @Override
    public CacheErrorHandler errorHandler() {
        // Cache read errors become misses. Direct Redis authorization checks are independent.
        return new LoggingCacheErrorHandler();
    }

    @Bean
    public RedisCacheManager cacheManager(RedisConnectionFactory connectionFactory,
                                          BookCacheProperties cache) {
        JacksonJsonRedisSerializer<BookResponse> serializer =
                new JacksonJsonRedisSerializer<>(BookResponse.class);

        RedisCacheConfiguration config = RedisCacheConfiguration
                .defaultCacheConfig()
                .entryTtl(cache.timeToLive())
                .serializeKeysWith(
                        RedisSerializationContext
                                .SerializationPair
                                .fromSerializer(new StringRedisSerializer()))
                .serializeValuesWith(
                        RedisSerializationContext
                                .SerializationPair
                                .fromSerializer(serializer))
                .disableCachingNullValues();

        // Finish eviction before a client can issue its next read.
        RedisCacheWriter writer = RedisCacheWriter.create(connectionFactory, options -> options.immediateWrites());
        return RedisCacheManager.builder(writer)
                .cacheDefaults(config)
                .transactionAware()
                .build();
    }

    @Bean
    public StringRedisTemplate stringRedisTemplate(RedisConnectionFactory connectionFactory) {
        return new StringRedisTemplate(connectionFactory);
    }
}
