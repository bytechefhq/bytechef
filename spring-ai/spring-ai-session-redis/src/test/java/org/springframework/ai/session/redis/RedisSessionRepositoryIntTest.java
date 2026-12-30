/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package org.springframework.ai.session.redis;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.spy;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Queue;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockito.stubbing.Answer;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.session.EventFilter;
import org.springframework.ai.session.EventType;
import org.springframework.ai.session.Session;
import org.springframework.ai.session.SessionAttributes;
import org.springframework.ai.session.SessionEvent;
import org.springframework.ai.session.SessionRepository;
import org.springframework.ai.session.compaction.CompactionBoundary;
import org.springframework.ai.session.store.ConditionalWriteRetry;
import org.springframework.ai.session.store.UnreadableSessionDocumentException;
import org.springframework.ai.test.session.AbstractSessionRepositoryContractTests;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.utility.DockerImageName;
import redis.clients.jedis.RedisClient;

/**
 * @author Ivica Cardic
 */
class RedisSessionRepositoryIntTest extends AbstractSessionRepositoryContractTests {

    private static final int CONTENTION_EVENTS_PER_THREAD = 5;
    private static final int CONTENTION_MAX_ATTEMPTS = 50;
    private static final int CONTENTION_THREAD_COUNT = 8;
    private static final String KEY_PREFIX = "int-test-session:";

    private static GenericContainer<?> redis;
    private static RedisClient redisClient;
    private static RedisSessionRepository redisSessionRepository;

    @BeforeAll
    static void beforeAll() {
        redis = new GenericContainer<>(DockerImageName.parse("redis:7-alpine"))
            .withExposedPorts(6379);

        redis.start();

        redisClient = RedisClient.create(redis.getHost(), redis.getMappedPort(6379));

        redisSessionRepository = RedisSessionRepository.builder()
            .jedis(redisClient)
            .keyPrefix(KEY_PREFIX)
            .build();
    }

    @AfterAll
    static void afterAll() {
        if (redisClient != null) {
            redisClient.close();
        }

        if (redis != null) {
            redis.stop();
        }
    }

    @Override
    protected SessionRepository createRepository() {
        return RedisSessionRepository.builder()
            .jedis(redisClient)
            .keyPrefix("contract-" + UUID.randomUUID() + ":")
            .build();
    }

    private Session saveSession(String id) {
        return redisSessionRepository.save(Session.builder()
            .id(id)
            .metadata(SessionAttributes.PRINCIPAL_NAME, "user-1")
            .createdAt(Instant.now())
            .build());
    }

    private SessionEvent event(String sessionId, String text) {
        return SessionEvent.builder()
            .sessionId(sessionId)
            .message(new UserMessage(text))
            .build();
    }

    @Test
    void testSaveAndFindById() {
        saveSession("s-find");

        Session foundSession = redisSessionRepository.findById("s-find");

        assertNotNull(foundSession);
        assertEquals("user-1", SessionAttributes.principalName(Objects.requireNonNull(foundSession)));
    }

    @Test
    void testAppendEventIncrementsVersionAndIsReadable() {
        saveSession("s-append");

        assertEquals(0L, redisSessionRepository.getEventVersion("s-append"));

        redisSessionRepository.appendEvent(event("s-append", "hello"));

        assertEquals(1L, redisSessionRepository.getEventVersion("s-append"));

        List<SessionEvent> events = redisSessionRepository.findEvents("s-append", EventFilter.all());

        assertEquals(1, events.size());
        assertEquals("hello", events.get(0)
            .getMessage()
            .getText());
    }

    @Test
    void testAppendEventKeepsMetadataSavedConcurrently() {
        saveSession("int-race");

        Runnable[] afterNextGet = new Runnable[1];

        RedisSessionRepository interleavingRepository = interleavingRepository(KEY_PREFIX, afterNextGet);

        afterNextGet[0] = () -> redisSessionRepository.save(Session.builder()
            .id("int-race")
            .metadata(SessionAttributes.PRINCIPAL_NAME, "user-1")
            .createdAt(Instant.now())
            .metadata(Map.of("title", "saved concurrently"))
            .build());

        interleavingRepository.appendEvent(event("int-race", "appended"));

        Session session = Objects.requireNonNull(redisSessionRepository.findById("int-race"));

        assertEquals("saved concurrently", session.metadata()
            .get("title"));
        assertEquals(1, redisSessionRepository.findEvents("int-race", EventFilter.all())
            .size());
    }

    @Test
    void testSaveKeepsEventAppendedConcurrently() {
        saveSession("int-race-save");

        Runnable[] afterNextGet = new Runnable[1];

        RedisSessionRepository interleavingRepository = interleavingRepository(KEY_PREFIX, afterNextGet);

        afterNextGet[0] = () -> redisSessionRepository.appendEvent(event("int-race-save", "appended"));

        interleavingRepository.save(Session.builder()
            .id("int-race-save")
            .metadata(SessionAttributes.PRINCIPAL_NAME, "user-1")
            .createdAt(Instant.now())
            .metadata(Map.of("title", "saved"))
            .build());

        Session session = Objects.requireNonNull(redisSessionRepository.findById("int-race-save"));

        assertEquals("saved", session.metadata()
            .get("title"));
        assertEquals(1, redisSessionRepository.findEvents("int-race-save", EventFilter.all())
            .size());
    }

    @Test
    void testSaveIfAbsentInsertsOnlyOnce() {
        Session session = Session.builder()
            .id("int-absent")
            .metadata(SessionAttributes.PRINCIPAL_NAME, "user-1")
            .createdAt(Instant.now())
            .build();

        assertTrue(redisSessionRepository.saveIfAbsent(session));
        assertFalse(redisSessionRepository.saveIfAbsent(session));
    }

    @Test
    void testAppendEventsKeepsTheArchivedEventOutOfTheActiveViewOnly() {
        saveSession("int-replace");

        SessionEvent oldEvent = event("int-replace", "old");

        redisSessionRepository.appendEvent(oldEvent);

        long currentVersion = redisSessionRepository.getEventVersion("int-replace");

        assertTrue(
            redisSessionRepository.appendEvents("int-replace", archiveAndAppend(oldEvent, "new"), currentVersion));

        List<SessionEvent> events = redisSessionRepository.findEvents("int-replace", EventFilter.all());

        assertEquals(3, events.size());
        assertEquals("old", events.get(0)
            .getMessage()
            .getText());
        assertEquals(EventType.COMPACTION, events.get(1)
            .getType());
        assertEquals("new", events.get(2)
            .getMessage()
            .getText());
        assertEquals(1, redisSessionRepository.findEvents("int-replace", EventFilter.active())
            .size());
        assertEquals(currentVersion + 1, redisSessionRepository.getEventVersion("int-replace"));
    }

    @Test
    void testDeleteExpiredSessionsKeepsSessionExtendedConcurrently() {
        String keyPrefix = "int-test-expiry:";

        RedisSessionRepository expiryRepository = RedisSessionRepository.builder()
            .jedis(redisClient)
            .keyPrefix(keyPrefix)
            .build();

        expiryRepository.save(Session.builder()
            .id("int-extended")
            .metadata(SessionAttributes.PRINCIPAL_NAME, "user-1")
            .createdAt(Instant.now()
                .minusSeconds(120))
            .expiresAt(Instant.now()
                .minusSeconds(60))
            .build());

        Runnable[] afterNextGet = new Runnable[1];

        RedisSessionRepository interleavingRepository = interleavingRepository(keyPrefix, afterNextGet);

        afterNextGet[0] = () -> expiryRepository.save(Session.builder()
            .id("int-extended")
            .metadata(SessionAttributes.PRINCIPAL_NAME, "user-1")
            .createdAt(Instant.now())
            .expiresAt(Instant.now()
                .plusSeconds(3600))
            .build());

        assertEquals(0, interleavingRepository.deleteExpiredSessions(Instant.now()));
        assertNotNull(expiryRepository.findById("int-extended"));
    }

    @Test
    void testSaveUpdatesDocumentWrittenWithoutRevision() {
        redisClient.set(
            KEY_PREFIX + "int-legacy",
            "{\"id\":\"int-legacy\",\"userId\":\"user-1\",\"createdAtEpochMilli\":1," +
                "\"expiresAtEpochMilli\":null,\"metadata\":{},\"version\":2,\"events\":[]}");

        redisSessionRepository.appendEvent(event("int-legacy", "appended"));

        assertEquals("hash", redisClient.type(KEY_PREFIX + "int-legacy"));
        assertEquals("1", redisClient.hget(KEY_PREFIX + "int-legacy", RedisSessionRepository.REVISION_FIELD));
        assertEquals(3L, redisSessionRepository.getEventVersion("int-legacy"));
        assertEquals(1, redisSessionRepository.findEvents("int-legacy", EventFilter.all())
            .size());
    }

    @Test
    void testAppendEventRetriesWhenPlainStringDocumentChangesConcurrently() {
        String key = KEY_PREFIX + "int-legacy-race";

        redisClient.set(key, legacyDocument("int-legacy-race", "{}"));

        Runnable[] afterNextGet = new Runnable[1];

        RedisSessionRepository interleavingRepository = interleavingRepository(KEY_PREFIX, afterNextGet);

        afterNextGet[0] = () -> redisClient.set(key, legacyDocument("int-legacy-race", "{\"title\":\"changed\"}"));

        interleavingRepository.appendEvent(event("int-legacy-race", "appended"));

        Session session = Objects.requireNonNull(redisSessionRepository.findById("int-legacy-race"));

        assertEquals("hash", redisClient.type(key));
        assertEquals("changed", session.metadata()
            .get("title"));
        assertEquals(1, redisSessionRepository.findEvents("int-legacy-race", EventFilter.all())
            .size());
    }

    @Test
    void testDeleteExpiredSessionsDeletesExpiredPlainStringDocument() {
        String keyPrefix = "int-test-legacy-expiry:";

        long expiredAt = Instant.now()
            .minusSeconds(60)
            .toEpochMilli();

        redisClient.set(
            keyPrefix + "int-legacy-expired",
            "{\"id\":\"int-legacy-expired\",\"userId\":\"user-1\",\"createdAtEpochMilli\":1," +
                "\"expiresAtEpochMilli\":" + expiredAt + ",\"metadata\":{},\"version\":0,\"events\":[]}");

        RedisSessionRepository legacyRepository = RedisSessionRepository.builder()
            .jedis(redisClient)
            .keyPrefix(keyPrefix)
            .build();

        assertEquals(1, legacyRepository.deleteExpiredSessions(Instant.now()));
        assertNull(legacyRepository.findById("int-legacy-expired"));
    }

    @Test
    void testDeleteExpiredSessionsKeepsPlainStringDocumentChangedAfterItWasRead() {
        String keyPrefix = "int-test-legacy-race-expiry:";
        String key = keyPrefix + "int-legacy-extended";

        long expiredAt = Instant.now()
            .minusSeconds(60)
            .toEpochMilli();
        long extendedExpiresAt = Instant.now()
            .plusSeconds(3600)
            .toEpochMilli();

        redisClient.set(key, legacyDocument("int-legacy-extended", "{}", expiredAt));

        Runnable[] afterNextGet = new Runnable[1];

        RedisSessionRepository interleavingRepository = interleavingRepository(keyPrefix, afterNextGet);

        afterNextGet[0] = () -> redisClient.set(key, legacyDocument("int-legacy-extended", "{}", extendedExpiresAt));

        try {
            assertEquals(0, interleavingRepository.deleteExpiredSessions(Instant.now()));
            assertEquals("string", redisClient.type(key));

            Session session = Objects.requireNonNull(interleavingRepository.findById("int-legacy-extended"));

            assertEquals(Instant.ofEpochMilli(extendedExpiresAt), session.expiresAt());
        } finally {
            redisClient.del(key);
        }
    }

    @Test
    void testAppendEventsRacingAConcurrentSaveReturnsFalseAndKeepsTheRefreshedExpiry() {
        saveSession("int-compaction-race");

        SessionEvent firstEvent = event("int-compaction-race", "first");

        redisSessionRepository.appendEvent(firstEvent);

        long version = redisSessionRepository.getEventVersion("int-compaction-race");

        Instant refreshedExpiresAt = Instant.ofEpochMilli(Instant.now()
            .plusSeconds(7200)
            .toEpochMilli());

        Runnable[] afterNextGet = new Runnable[1];

        RedisSessionRepository interleavingRepository = interleavingRepository(KEY_PREFIX, afterNextGet);

        afterNextGet[0] = () -> redisSessionRepository.save(Session.builder()
            .id("int-compaction-race")
            .metadata(SessionAttributes.PRINCIPAL_NAME, "user-1")
            .createdAt(Instant.now())
            .expiresAt(refreshedExpiresAt)
            .build());

        assertFalse(interleavingRepository.appendEvents(
            "int-compaction-race", archiveAndAppend(firstEvent, "compacted"), version));

        Session session = Objects.requireNonNull(redisSessionRepository.findById("int-compaction-race"));

        assertEquals(refreshedExpiresAt, session.expiresAt());
        assertEquals(version, redisSessionRepository.getEventVersion("int-compaction-race"));
        assertEquals(List.of("first"), redisSessionRepository.findEvents("int-compaction-race", EventFilter.active())
            .stream()
            .map(sessionEvent -> sessionEvent.getMessage()
                .getText())
            .toList());
    }

    @Test
    void testConcurrentAppendsFromManyThreadsAreAllKept() throws InterruptedException {
        saveSession("int-contention");

        AtomicInteger retryCount = new AtomicInteger();
        AtomicInteger readCount = new AtomicInteger();
        CountDownLatch firstReadsLatch = new CountDownLatch(CONTENTION_THREAD_COUNT);

        RedisClient contendedRedisClient = spy(redisClient);

        doAnswer(invocation -> {
            Object value = invocation.callRealMethod();

            if (readCount.getAndIncrement() < CONTENTION_THREAD_COUNT) {
                firstReadsLatch.countDown();

                if (!firstReadsLatch.await(30, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Timed out waiting for every thread to read the session");
                }
            }

            return value;
        }).when(contendedRedisClient)
            .hmget(anyString(), any(String[].class));

        RedisSessionRepository contendedRepository = RedisSessionRepository.builder()
            .jedis(contendedRedisClient)
            .keyPrefix(KEY_PREFIX)
            .conditionalWriteRetry(new ConditionalWriteRetry(
                CONTENTION_MAX_ATTEMPTS, ConditionalWriteRetry.DEFAULT_BASE_DELAY_MILLIS,
                ConditionalWriteRetry.DEFAULT_MAX_DELAY_MILLIS, delayMillis -> {
                    retryCount.incrementAndGet();

                    sleep(delayMillis);
                }))
            .build();

        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(CONTENTION_THREAD_COUNT);
        Queue<Throwable> failures = new ConcurrentLinkedQueue<>();

        try (ExecutorService executorService = Executors.newFixedThreadPool(CONTENTION_THREAD_COUNT)) {
            for (int threadIndex = 0; threadIndex < CONTENTION_THREAD_COUNT; threadIndex++) {
                int currentThreadIndex = threadIndex;

                executorService.execute(() -> {
                    try {
                        if (!startLatch.await(30, TimeUnit.SECONDS)) {
                            throw new IllegalStateException("Timed out waiting for the start signal");
                        }

                        for (int eventIndex = 0; eventIndex < CONTENTION_EVENTS_PER_THREAD; eventIndex++) {
                            contendedRepository.appendEvent(
                                event("int-contention", "thread-" + currentThreadIndex + "-event-" + eventIndex));
                        }
                    } catch (Throwable throwable) {
                        failures.add(throwable);
                    } finally {
                        doneLatch.countDown();
                    }
                });
            }

            startLatch.countDown();

            assertTrue(doneLatch.await(2, TimeUnit.MINUTES));
        }

        assertTrue(failures.isEmpty(), () -> "Appending threads failed: " + failures);

        int expectedEventCount = CONTENTION_THREAD_COUNT * CONTENTION_EVENTS_PER_THREAD;

        Set<String> eventTexts = redisSessionRepository.findEvents("int-contention", EventFilter.all())
            .stream()
            .filter(SessionEvent::hasMessage)
            .map(sessionEvent -> sessionEvent.getMessage()
                .getText())
            .collect(Collectors.toSet());

        assertEquals(expectedEventCount, eventTexts.size());
        assertEquals(expectedEventCount, redisSessionRepository.getEventVersion("int-contention"));
        assertTrue(
            retryCount.get() >= CONTENTION_THREAD_COUNT - 1,
            () -> "Expected every thread but one to retry its first append, but retries were " + retryCount.get());
    }

    @Test
    void testCompactionPrunesArchivedEventsBeyondTheLimit() {
        RedisSessionRepository limitedRepository = RedisSessionRepository.builder()
            .jedis(redisClient)
            .keyPrefix(KEY_PREFIX)
            .maxArchivedEvents(1)
            .build();

        saveSession("int-prune");

        SessionEvent firstEvent = event("int-prune", "first");
        SessionEvent secondEvent = event("int-prune", "second");

        limitedRepository.appendEvent(firstEvent);
        limitedRepository.appendEvent(secondEvent);

        assertTrue(limitedRepository.appendEvents(
            "int-prune", archiveAndAppend(firstEvent, "summary one"), limitedRepository.getEventVersion("int-prune")));
        assertTrue(limitedRepository.appendEvents(
            "int-prune", archiveAndAppend(secondEvent, "summary two"),
            limitedRepository.getEventVersion("int-prune")));

        List<String> texts = limitedRepository.findEvents("int-prune", EventFilter.all())
            .stream()
            .filter(SessionEvent::hasMessage)
            .map(sessionEvent -> sessionEvent.getMessage()
                .getText())
            .toList();

        assertEquals(List.of("second", "summary one", "summary two"), texts);
    }

    @Test
    void testSaveIfAbsentOnKeyOfAnotherTypeFailsNamingKeyAndType() {
        String key = KEY_PREFIX + "int-list";

        redisClient.rpush(key, "item");

        try {
            IllegalStateException exception = assertThrows(
                IllegalStateException.class, () -> redisSessionRepository.saveIfAbsent(Session.builder()
                    .id("int-list")
                    .metadata(SessionAttributes.PRINCIPAL_NAME, "user-1")
                    .createdAt(Instant.now())
                    .build()));

            assertTrue(exception.getMessage()
                .contains(key), exception.getMessage());
            assertTrue(exception.getMessage()
                .contains("list"), exception.getMessage());
            assertEquals("list", redisClient.type(key));
        } finally {
            redisClient.del(key);
        }
    }

    @Test
    void testAppendEventFailsWithoutRetryingWhenKeyTurnsIntoAnotherType() {
        String key = KEY_PREFIX + "int-retyped";

        saveSession("int-retyped");

        Runnable[] afterNextGet = new Runnable[1];

        RedisSessionRepository interleavingRepository = interleavingRepository(KEY_PREFIX, afterNextGet);

        afterNextGet[0] = () -> {
            redisClient.del(key);
            redisClient.sadd(key, "member");
        };

        try {
            IllegalStateException exception = assertThrows(
                IllegalStateException.class, () -> interleavingRepository.appendEvent(event("int-retyped", "lost")));

            assertTrue(exception.getMessage()
                .contains("set"), exception.getMessage());
            assertFalse(exception.getMessage()
                .contains("concurrent writers"), exception.getMessage());
            assertEquals("set", redisClient.type(key));
        } finally {
            redisClient.del(key);
        }
    }

    @Test
    void testAppendEventToHashWithoutRevisionFailsWithoutRetrying() {
        String key = KEY_PREFIX + "int-unversioned";

        saveSession("int-unversioned");

        redisClient.hdel(key, RedisSessionRepository.REVISION_FIELD);

        try {
            IllegalStateException exception = assertThrows(
                IllegalStateException.class,
                () -> redisSessionRepository.appendEvent(event("int-unversioned", "lost")));

            assertTrue(exception.getMessage()
                .contains("no " + RedisSessionRepository.REVISION_FIELD + " field"), exception.getMessage());
            assertFalse(exception.getMessage()
                .contains("concurrent writers"), exception.getMessage());
            assertEquals(0L, redisSessionRepository.getEventVersion("int-unversioned"));
        } finally {
            redisClient.del(key);
        }
    }

    @Test
    void testHashWithRevisionButNoDocumentIsUnreadableAndSkippedBySweeps() {
        String keyPrefix = "int-test-headless:";
        String key = keyPrefix + "int-headless";

        RedisSessionRepository headlessRepository = RedisSessionRepository.builder()
            .jedis(redisClient)
            .keyPrefix(keyPrefix)
            .build();

        headlessRepository.save(Session.builder()
            .id("int-headless-expired")
            .metadata(SessionAttributes.PRINCIPAL_NAME, "user-1")
            .createdAt(Instant.now()
                .minusSeconds(120))
            .expiresAt(Instant.now()
                .minusSeconds(60))
            .build());

        redisClient.hset(key, RedisSessionRepository.REVISION_FIELD, "3");

        try {
            UnreadableSessionDocumentException exception = assertThrows(
                UnreadableSessionDocumentException.class, () -> headlessRepository.findById("int-headless"));

            assertTrue(exception.getMessage()
                .contains(key), exception.getMessage());
            assertThrows(UnreadableSessionDocumentException.class, () -> headlessRepository.save(Session.builder()
                .id("int-headless")
                .metadata(SessionAttributes.PRINCIPAL_NAME, "user-1")
                .createdAt(Instant.now())
                .build()));
            assertEquals(List.of("int-headless-expired"),
                headlessRepository.findByMetadata(SessionAttributes.PRINCIPAL_NAME, "user-1")
                    .stream()
                    .map(Session::id)
                    .toList());
            assertEquals(1, headlessRepository.deleteExpiredSessions(Instant.now()));
            assertEquals("hash", redisClient.type(key));
        } finally {
            redisClient.del(key);
        }
    }

    @Test
    void testSweepSkipsKeyOfAnotherTypeAndReadOfItFails() {
        String keyPrefix = "int-test-wrong-type:";
        String listKey = keyPrefix + "int-list";

        RedisSessionRepository wrongTypeRepository = RedisSessionRepository.builder()
            .jedis(redisClient)
            .keyPrefix(keyPrefix)
            .build();

        wrongTypeRepository.save(Session.builder()
            .id("int-wrong-type-expired")
            .metadata(SessionAttributes.PRINCIPAL_NAME, "user-1")
            .createdAt(Instant.now()
                .minusSeconds(120))
            .expiresAt(Instant.now()
                .minusSeconds(60))
            .build());

        redisClient.rpush(listKey, "item");

        try {
            assertEquals(1, wrongTypeRepository.deleteExpiredSessions(Instant.now()));
            assertNull(wrongTypeRepository.findById("int-wrong-type-expired"));
            assertEquals("list", redisClient.type(listKey));

            UnreadableSessionDocumentException exception = assertThrows(
                UnreadableSessionDocumentException.class, () -> wrongTypeRepository.findById("int-list"));

            assertTrue(exception.getMessage()
                .contains(listKey), exception.getMessage());
        } finally {
            redisClient.del(listKey);
        }
    }

    @Test
    void testScansStayWithinTheTenantPrefix() {
        RedisSessionRepository tenant1Repository = RedisSessionRepository.builder()
            .jedis(redisClient)
            .keyPrefix("bytechef-session:tenant1:")
            .build();
        RedisSessionRepository tenant10Repository = RedisSessionRepository.builder()
            .jedis(redisClient)
            .keyPrefix("bytechef-session:tenant10:")
            .build();

        for (RedisSessionRepository tenantRepository : List.of(tenant1Repository, tenant10Repository)) {
            tenantRepository.save(Session.builder()
                .id("tenant-expired")
                .metadata(SessionAttributes.PRINCIPAL_NAME, "tenant-user")
                .createdAt(Instant.now()
                    .minusSeconds(120))
                .expiresAt(Instant.now()
                    .minusSeconds(60))
                .build());
            tenantRepository.save(Session.builder()
                .id("tenant-live")
                .metadata(SessionAttributes.PRINCIPAL_NAME, "tenant-user")
                .createdAt(Instant.now())
                .build());
        }

        tenant1Repository.appendEvent(event("tenant-live", "tenant1 event"));
        tenant10Repository.appendEvent(event("tenant-live", "tenant10 event"));

        assertEquals(Set.of("tenant-expired", "tenant-live"),
            tenant1Repository.findByMetadata(SessionAttributes.PRINCIPAL_NAME, "tenant-user")
                .stream()
                .map(Session::id)
                .collect(Collectors.toSet()));
        assertEquals(2, tenant1Repository.findByMetadata(SessionAttributes.PRINCIPAL_NAME, "tenant-user")
            .size());
        assertEquals(List.of("tenant1 event"), tenant1Repository.findEvents("tenant-live", EventFilter.all())
            .stream()
            .filter(SessionEvent::hasMessage)
            .map(sessionEvent -> sessionEvent.getMessage()
                .getText())
            .toList());
        assertEquals(1, tenant1Repository.deleteExpiredSessions(Instant.now()));
        assertNull(tenant1Repository.findById("tenant-expired"));
        assertNotNull(tenant10Repository.findById("tenant-expired"));
        assertNotNull(tenant10Repository.findById("tenant-live"));
    }

    @Test
    void testAppendEventToSessionDeletedBetweenReadAndConditionalWriteThrowsSessionNotFound() {
        String key = KEY_PREFIX + "int-deleted";

        saveSession("int-deleted");

        Runnable[] afterNextGet = new Runnable[1];

        RedisSessionRepository interleavingRepository = interleavingRepository(KEY_PREFIX, afterNextGet);

        afterNextGet[0] = () -> redisClient.del(key);

        IllegalArgumentException exception = assertThrows(
            IllegalArgumentException.class, () -> interleavingRepository.appendEvent(event("int-deleted", "lost")));

        assertTrue(exception.getMessage()
            .contains("Session not found"), exception.getMessage());
        assertFalse(redisClient.exists(key));
    }

    @Test
    void testAppendEventOnMissingSessionThrows() {
        assertThrows(IllegalArgumentException.class, () -> redisSessionRepository.appendEvent(event("nope", "x")));
    }

    @Test
    void testFindEventsReturnsEmptyForUnknownSession() {
        assertTrue(redisSessionRepository.findEvents("unknown", EventFilter.all())
            .isEmpty());
    }

    @Test
    void testFindEventsLastN() {
        saveSession("s-lastn");

        redisSessionRepository.appendEvent(event("s-lastn", "one"));
        redisSessionRepository.appendEvent(event("s-lastn", "two"));
        redisSessionRepository.appendEvent(event("s-lastn", "three"));

        List<SessionEvent> events = redisSessionRepository.findEvents("s-lastn", EventFilter.lastN(2));

        assertEquals(2, events.size());
        assertEquals("two", events.get(0)
            .getMessage()
            .getText());
        assertEquals("three", events.get(1)
            .getMessage()
            .getText());
    }

    @Test
    void testAppendEventsCasSucceedsThenFailsOnStaleVersion() {
        saveSession("s-cas");

        SessionEvent firstEvent = event("s-cas", "v1");

        redisSessionRepository.appendEvent(firstEvent);

        long version = redisSessionRepository.getEventVersion("s-cas");

        assertTrue(redisSessionRepository.appendEvents("s-cas", archiveAndAppend(firstEvent, "compacted"), version));
        assertFalse(redisSessionRepository.appendEvents("s-cas", archiveAndAppend(firstEvent, "again"), version));
    }

    @Test
    void testFindByUserIdAndDelete() {
        saveSession("s-del");

        assertTrue(redisSessionRepository.findByMetadata(SessionAttributes.PRINCIPAL_NAME, "user-1")
            .stream()
            .map(Session::id)
            .toList()
            .contains("s-del"));

        redisSessionRepository.delete("s-del");

        assertNull(redisSessionRepository.findById("s-del"));
    }

    @Test
    void testDeleteExpiredSessionsDeletesOnlyExpiredSessions() {
        redisSessionRepository.save(Session.builder()
            .id("s-expired")
            .metadata(SessionAttributes.PRINCIPAL_NAME, "user-1")
            .createdAt(Instant.now()
                .minusSeconds(120))
            .expiresAt(Instant.now()
                .minusSeconds(60))
            .build());

        saveSession("s-live");

        assertEquals(1, redisSessionRepository.deleteExpiredSessions(Instant.now()));
        assertNull(redisSessionRepository.findById("s-expired"));
        assertNotNull(redisSessionRepository.findById("s-live"));
    }

    private static RedisSessionRepository interleavingRepository(String keyPrefix, Runnable[] afterNextGet) {
        RedisClient interleavingRedisClient = spy(redisClient);

        Answer<Object> runAfterNextGet = invocation -> {
            Object value = invocation.callRealMethod();

            Runnable runnable = afterNextGet[0];

            if (runnable != null) {
                afterNextGet[0] = null;

                runnable.run();
            }

            return value;
        };

        doAnswer(runAfterNextGet).when(interleavingRedisClient)
            .get(anyString());
        doAnswer(runAfterNextGet).when(interleavingRedisClient)
            .hmget(anyString(), any(String[].class));

        return RedisSessionRepository.builder()
            .jedis(interleavingRedisClient)
            .keyPrefix(keyPrefix)
            .build();
    }

    private static String legacyDocument(String sessionId, String metadata) {
        return legacyDocument(sessionId, metadata, null);
    }

    private static String legacyDocument(String sessionId, String metadata, Long expiresAtEpochMilli) {
        return "{\"id\":\"" + sessionId + "\",\"userId\":\"user-1\",\"createdAtEpochMilli\":1," +
            "\"expiresAtEpochMilli\":" + expiresAtEpochMilli + ",\"metadata\":" + metadata +
            ",\"version\":0,\"events\":[]}";
    }

    private static void sleep(long delayMillis) {
        try {
            Thread.sleep(delayMillis);
        } catch (InterruptedException interruptedException) {
            Thread.currentThread()
                .interrupt();

            throw new IllegalStateException(interruptedException);
        }
    }

    private List<SessionEvent> archiveAndAppend(SessionEvent archivedEvent, String insertedText) {
        String sessionId = archivedEvent.getSessionId();

        List<String> preservedEventIds = redisSessionRepository.findEvents(sessionId, EventFilter.active())
            .stream()
            .map(SessionEvent::getId)
            .filter(eventId -> !eventId.equals(archivedEvent.getId()))
            .toList();

        CompactionBoundary compactionBoundary = new CompactionBoundary(
            String.valueOf(UUID.randomUUID()), List.of(), List.of(), preservedEventIds, 1, 0, "test");

        SessionEvent compactionEvent = SessionEvent.builder()
            .id(compactionBoundary.id())
            .sessionId(sessionId)
            .type(EventType.COMPACTION)
            .payload(compactionBoundary.toPayload())
            .build();

        return List.of(compactionEvent, event(sessionId, insertedText));
    }
}
