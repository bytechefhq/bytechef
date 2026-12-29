/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.tenant.TenantContext;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContextImpl;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class EmbeddedSearchFacadeTest {

    private final EmbeddedSearchAssetProvider connectedUserProvider = mock(EmbeddedSearchAssetProvider.class);
    private final EmbeddedSearchAssetProvider integrationProvider = mock(EmbeddedSearchAssetProvider.class);
    private final EmbeddedSearchFacade embeddedSearchFacade = new EmbeddedSearchFacadeImpl(
        List.of(connectedUserProvider, integrationProvider));

    @Test
    void testAsksOnlyTheProvidersOfTheRequestedTypes() {
        IntegrationSearchResult integrationSearchResult = new IntegrationSearchResult(1L, "Slack", null);

        when(connectedUserProvider.getAssetType()).thenReturn(EmbeddedSearchAssetType.CONNECTED_USER);
        when(integrationProvider.getAssetType()).thenReturn(EmbeddedSearchAssetType.INTEGRATION);
        when(integrationProvider.search("slack", 5, 2L)).thenAnswer(invocation -> List.of(integrationSearchResult));

        List<EmbeddedSearchResult> results = embeddedSearchFacade.search(
            "slack", 5, Set.of(EmbeddedSearchAssetType.INTEGRATION), 2L);

        assertThat(results).containsExactly(integrationSearchResult);

        verify(connectedUserProvider, never()).search("slack", 5, 2L);
    }

    @Test
    void testCombinesTheResultsOfEveryRequestedType() {
        ConnectedUserResult connectedUserResult = new ConnectedUserResult();
        IntegrationSearchResult integrationSearchResult = new IntegrationSearchResult(1L, "Slack", null);

        when(connectedUserProvider.getAssetType()).thenReturn(EmbeddedSearchAssetType.CONNECTED_USER);
        when(connectedUserProvider.search("s", 5, null)).thenAnswer(invocation -> List.of(connectedUserResult));
        when(integrationProvider.getAssetType()).thenReturn(EmbeddedSearchAssetType.INTEGRATION);
        when(integrationProvider.search("s", 5, null)).thenAnswer(invocation -> List.of(integrationSearchResult));

        List<EmbeddedSearchResult> results = embeddedSearchFacade.search(
            "s", 5, Set.of(EmbeddedSearchAssetType.CONNECTED_USER, EmbeddedSearchAssetType.INTEGRATION), null);

        assertThat(results).containsExactly(connectedUserResult, integrationSearchResult);
    }

    @Test
    void testRunsTheProvidersInParallelWithTheTenantAndUserOfTheCaller() {
        assumeTrue(ForkJoinPool.getCommonPoolParallelism() > 1, "The common pool has no second thread");

        CountDownLatch startedLatch = new CountDownLatch(2);
        List<Caller> callers = new CopyOnWriteArrayList<>();
        TestingAuthenticationToken authentication = new TestingAuthenticationToken("admin", "password");

        when(connectedUserProvider.getAssetType()).thenReturn(EmbeddedSearchAssetType.CONNECTED_USER);
        when(connectedUserProvider.search("s", 5, null))
            .thenAnswer(invocation -> awaitOtherProvider(startedLatch, callers));
        when(integrationProvider.getAssetType()).thenReturn(EmbeddedSearchAssetType.INTEGRATION);
        when(integrationProvider.search("s", 5, null))
            .thenAnswer(invocation -> awaitOtherProvider(startedLatch, callers));

        SecurityContextHolder.setContext(new SecurityContextImpl(authentication));

        try {
            TenantContext.runWithTenantId(
                "000042",
                () -> embeddedSearchFacade.search(
                    "s", 5, Set.of(EmbeddedSearchAssetType.CONNECTED_USER, EmbeddedSearchAssetType.INTEGRATION), null));
        } finally {
            SecurityContextHolder.clearContext();
        }

        Caller caller = new Caller("000042", authentication);

        assertThat(callers).containsExactly(caller, caller);
    }

    @Test
    void testWaitsForEveryProviderWhenOneFails() {
        CountDownLatch failingLatch = new CountDownLatch(1);
        AtomicBoolean otherProviderFinished = new AtomicBoolean();

        when(connectedUserProvider.getAssetType()).thenReturn(EmbeddedSearchAssetType.CONNECTED_USER);
        when(connectedUserProvider.search("s", 5, null)).thenAnswer(invocation -> {
            failingLatch.countDown();

            throw new IllegalStateException("Connected users are unavailable");
        });
        when(integrationProvider.getAssetType()).thenReturn(EmbeddedSearchAssetType.INTEGRATION);
        when(integrationProvider.search("s", 5, null)).thenAnswer(invocation -> {
            assertThat(failingLatch.await(10, TimeUnit.SECONDS)).isTrue();

            TimeUnit.MILLISECONDS.sleep(300);

            otherProviderFinished.set(true);

            return List.of();
        });

        Set<EmbeddedSearchAssetType> types = Set.of(
            EmbeddedSearchAssetType.CONNECTED_USER, EmbeddedSearchAssetType.INTEGRATION);

        assertThatThrownBy(() -> embeddedSearchFacade.search("s", 5, types, null))
            .hasRootCauseMessage("Connected users are unavailable");

        assertThat(otherProviderFinished).isTrue();
    }

    private static List<EmbeddedSearchResult> awaitOtherProvider(CountDownLatch startedLatch, List<Caller> callers)
        throws InterruptedException {

        startedLatch.countDown();

        assertThat(startedLatch.await(10, TimeUnit.SECONDS)).isTrue();

        SecurityContext securityContext = SecurityContextHolder.getContext();

        callers.add(new Caller(TenantContext.getCurrentTenantId(), securityContext.getAuthentication()));

        return List.of();
    }

    private record Caller(String tenantId, @Nullable Authentication authentication) {
    }

    private static final class ConnectedUserResult implements EmbeddedSearchResult {

        @Override
        public Long id() {
            return 7L;
        }

        @Override
        public String name() {
            return "Ann";
        }

        @Override
        public String description() {
            return null;
        }

        @Override
        public EmbeddedSearchAssetType type() {
            return EmbeddedSearchAssetType.CONNECTED_USER;
        }
    }
}
