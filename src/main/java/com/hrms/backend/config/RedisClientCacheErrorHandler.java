package com.hrms.backend.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.interceptor.CacheErrorHandler;
import org.springframework.cache.interceptor.CacheOperationInvocationContext;

public class RedisClientCacheErrorHandler implements CacheErrorHandler {
    
    private static final Logger logger = LoggerFactory.getLogger(RedisClientCacheErrorHandler.class);

    @Override
    public void handleCacheGetError(RuntimeException exception, org.springframework.cache.Cache cache, Object key) {
        logger.warn("Cache get error for key: {} - {}", key, exception.getMessage());
    }

    @Override
    public void handleCachePutError(RuntimeException exception, org.springframework.cache.Cache cache, Object key, Object value) {
        logger.warn("Cache put error for key: {} - {}", key, exception.getMessage());
    }

    @Override
    public void handleCacheEvictError(RuntimeException exception, org.springframework.cache.Cache cache, Object key) {
        logger.warn("Cache evict error for key: {} - {}", key, exception.getMessage());
    }

    @Override
    public void handleCacheClearError(RuntimeException exception, org.springframework.cache.Cache cache) {
        logger.warn("Cache clear error - {}", exception.getMessage());
    }
}
