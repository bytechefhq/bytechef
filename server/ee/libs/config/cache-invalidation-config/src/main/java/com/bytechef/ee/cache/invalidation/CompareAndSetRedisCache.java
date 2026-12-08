/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.cache.invalidation;

import com.bytechef.cache.CompareAndSetCache;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import org.springframework.data.redis.cache.RedisCache;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheWriter;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.connection.RedisScriptingCommands;
import org.springframework.data.redis.connection.ReturnType;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class CompareAndSetRedisCache extends RedisCache implements CompareAndSetCache {

    private static final byte[] EVICT_SCRIPT = """
        if redis.call('GET', KEYS[1]) == ARGV[1] then
            return redis.call('DEL', KEYS[1])
        end
        return 0
        """.getBytes(StandardCharsets.UTF_8);

    private static final byte[] REPLACE_SCRIPT = """
        if redis.call('GET', KEYS[1]) ~= ARGV[1] then
            return 0
        end
        if ARGV[3] == '0' then
            redis.call('SET', KEYS[1], ARGV[2])
        else
            redis.call('SET', KEYS[1], ARGV[2], 'PX', ARGV[3])
        end
        return 1
        """.getBytes(StandardCharsets.UTF_8);

    private final RedisConnectionFactory redisConnectionFactory;

    public CompareAndSetRedisCache(
        String name, RedisCacheWriter cacheWriter, RedisCacheConfiguration cacheConfiguration,
        RedisConnectionFactory redisConnectionFactory) {

        super(name, cacheWriter, cacheConfiguration);

        this.redisConnectionFactory = redisConnectionFactory;
    }

    @Override
    public boolean evict(Object key, Object expectedValue) {
        return execute(EVICT_SCRIPT, serializeKey(key), serializeCacheValue(expectedValue));
    }

    @Override
    public boolean replace(Object key, Object expectedValue, Object value) {
        RedisCacheConfiguration cacheConfiguration = getCacheConfiguration();

        RedisCacheWriter.TtlFunction ttlFunction = cacheConfiguration.getTtlFunction();

        Duration timeToLive = ttlFunction.getTimeToLive(key, value);

        long timeToLiveMillis = timeToLive == null || timeToLive.isNegative() ? 0 : timeToLive.toMillis();

        return execute(
            REPLACE_SCRIPT, serializeKey(key), serializeCacheValue(expectedValue), serializeCacheValue(value),
            Long.toString(timeToLiveMillis)
                .getBytes(StandardCharsets.UTF_8));
    }

    private boolean execute(byte[] script, byte[]... keyAndArguments) {
        try (RedisConnection redisConnection = redisConnectionFactory.getConnection()) {
            RedisScriptingCommands redisScriptingCommands = redisConnection.scriptingCommands();

            Long result = redisScriptingCommands.eval(script, ReturnType.INTEGER, 1, keyAndArguments);

            return result != null && result > 0;
        }
    }

    private byte[] serializeKey(Object key) {
        return serializeCacheKey(createCacheKey(key));
    }
}
