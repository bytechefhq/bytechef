/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.promotion.deployment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bytechef.ee.automation.configuration.promotion.deployment.ProjectDeploymentPromoter.SourceBinding;
import com.bytechef.ee.automation.promotion.dto.PromotionConnectionCandidate;
import com.bytechef.ee.automation.promotion.dto.PromotionConnectionMapping;
import com.bytechef.ee.automation.promotion.util.ExistingTargetConnectionMap;
import com.bytechef.platform.connection.domain.Connection;
import com.bytechef.platform.connection.service.ConnectionService;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class PromotionPreviewsTest {

    private static final Function<Connection, List<PromotionConnectionCandidate>> NO_CANDIDATES =
        connection -> List.of();

    private final ConnectionService connectionService = mock(ConnectionService.class);

    @Test
    void testNoBindingsProduceNoMappingsAndNoConnectionLookup() {
        assertThat(
            PromotionPreviews.connectionMappings(List.of(), new ExistingTargetConnectionMap(), connectionService,
                NO_CANDIDATES))
                    .isEmpty();

        verifyNoInteractions(connectionService);
    }

    @Test
    void testBindingsAreGroupedByConnectionAndLoadedInOneCall() {
        when(connectionService.getConnections(List.of(11L, 12L)))
            .thenReturn(List.of(connection(11L, "Sheets", "googleSheets", 1), connection(12L, "Slack", "slack", 2)));

        List<PromotionConnectionMapping> connectionMappings = PromotionPreviews.connectionMappings(
            List.of(
                new SourceBinding("uuid-1", "Orders", "googleSheets_1", "connectionId", 11L),
                new SourceBinding("uuid-2", "Invoices", "googleSheets_1", "connectionId", 11L),
                new SourceBinding("uuid-2", "Invoices", "slack_1", "connectionId", 12L)),
            new ExistingTargetConnectionMap(), connectionService, NO_CANDIDATES);

        assertThat(connectionMappings)
            .containsExactly(
                new PromotionConnectionMapping(
                    11L, "Sheets", "googleSheets", 1, null, List.of(),
                    List.of("Orders › googleSheets_1", "Invoices › googleSheets_1"), List.of()),
                new PromotionConnectionMapping(
                    12L, "Slack", "slack", 2, null, List.of(), List.of("Invoices › slack_1"), List.of()));

        verify(connectionService).getConnections(List.of(11L, 12L));
    }

    @Test
    void testOneNodeBoundUnderTwoKeysIsListedOnce() {
        when(connectionService.getConnections(List.of(11L)))
            .thenReturn(List.of(connection(11L, "Sheets", "googleSheets", 1)));

        List<PromotionConnectionMapping> connectionMappings = PromotionPreviews.connectionMappings(
            List.of(
                new SourceBinding("uuid-1", "Orders", "googleSheets_1", "connectionId", 11L),
                new SourceBinding("uuid-1", "Orders", "googleSheets_1", "otherConnectionId", 11L)),
            new ExistingTargetConnectionMap(), connectionService, NO_CANDIDATES);

        assertThat(connectionMappings)
            .singleElement()
            .extracting(PromotionConnectionMapping::usedBy)
            .isEqualTo(List.of("Orders › googleSheets_1"));
    }

    @Test
    void testSeveralExistingTargetConnectionsAreReportedWithoutASuggestion() {
        ExistingTargetConnectionMap existingTargetConnectionMap = new ExistingTargetConnectionMap();

        existingTargetConnectionMap.add(11L, 91L);
        existingTargetConnectionMap.add(11L, 93L);
        existingTargetConnectionMap.add(11L, 91L);

        when(connectionService.getConnections(List.of(11L)))
            .thenReturn(List.of(connection(11L, "Sheets", "googleSheets", 1)));

        List<PromotionConnectionMapping> connectionMappings = PromotionPreviews.connectionMappings(
            List.of(new SourceBinding("uuid-1", "Orders", "googleSheets_1", "connectionId", 11L)),
            existingTargetConnectionMap, connectionService,
            connection -> List.of(new PromotionConnectionCandidate(92L, "Sheets")));

        assertThat(connectionMappings)
            .singleElement()
            .satisfies(connectionMapping -> {
                assertThat(connectionMapping.suggestedTargetConnectionId()).isNull();
                assertThat(connectionMapping.existingTargetConnectionIds()).containsExactly(91L, 93L);
            });
    }

    @Test
    void testASingleExistingTargetConnectionOutranksTheSuggestion() {
        ExistingTargetConnectionMap existingTargetConnectionMap = new ExistingTargetConnectionMap();

        existingTargetConnectionMap.add(11L, 91L);

        when(connectionService.getConnections(List.of(11L)))
            .thenReturn(List.of(connection(11L, "Sheets", "googleSheets", 1)));

        List<PromotionConnectionMapping> connectionMappings = PromotionPreviews.connectionMappings(
            List.of(new SourceBinding("uuid-1", "Orders", "googleSheets_1", "connectionId", 11L)),
            existingTargetConnectionMap, connectionService,
            connection -> List.of(new PromotionConnectionCandidate(92L, "Sheets")));

        assertThat(connectionMappings)
            .singleElement()
            .extracting(PromotionConnectionMapping::suggestedTargetConnectionId)
            .isEqualTo(91L);
    }

    @Test
    void testSuggestionIsUsedWhenTheTargetHasNoBindingYet() {
        when(connectionService.getConnections(List.of(11L)))
            .thenReturn(List.of(connection(11L, "Sheets", "googleSheets", 1)));

        List<PromotionConnectionMapping> connectionMappings = PromotionPreviews.connectionMappings(
            List.of(new SourceBinding("uuid-1", "Orders", "googleSheets_1", "connectionId", 11L)),
            new ExistingTargetConnectionMap(), connectionService,
            connection -> List.of(new PromotionConnectionCandidate(92L, "Sheets")));

        assertThat(connectionMappings)
            .singleElement()
            .extracting(PromotionConnectionMapping::suggestedTargetConnectionId)
            .isEqualTo(92L);
    }

    @Test
    void testExtraUsagesContributeConnectionsWithNoSourceBinding() {
        when(connectionService.getConnections(List.of(11L, 13L)))
            .thenReturn(List.of(connection(11L, "Sheets", "googleSheets", 1), connection(13L, "Jira", "jira", 1)));

        List<PromotionConnectionMapping> connectionMappings = PromotionPreviews.connectionMappings(
            List.of(new SourceBinding("uuid-1", "Orders", "googleSheets_1", "connectionId", 11L)),
            new ExistingTargetConnectionMap(), Map.of(13L, List.of("component: jira")), connectionService,
            NO_CANDIDATES);

        assertThat(connectionMappings)
            .extracting(PromotionConnectionMapping::sourceConnectionId)
            .containsExactly(11L, 13L);
        assertThat(connectionMappings.get(1)
            .usedBy()).containsExactly("component: jira");
    }

    @Test
    void testABindingWithNoWorkflowUuidStillProducesAMapping() {
        when(connectionService.getConnections(List.of(11L)))
            .thenReturn(List.of(connection(11L, "Sheets", "googleSheets", 1)));

        List<PromotionConnectionMapping> connectionMappings = PromotionPreviews.connectionMappings(
            List.of(new SourceBinding(null, "Orders", "googleSheets_1", "connectionId", 11L)),
            new ExistingTargetConnectionMap(),
            connectionService, NO_CANDIDATES);

        assertThat(connectionMappings)
            .singleElement()
            .extracting(PromotionConnectionMapping::sourceConnectionId)
            .isEqualTo(11L);
    }

    @Test
    void testTargetCandidatesAreLookedUpPerSourceConnection() {
        Connection sourceConnection = connection(11L, "Sheets", "googleSheets", 1);

        when(connectionService.getConnections(List.of(11L))).thenReturn(List.of(sourceConnection));

        List<PromotionConnectionCandidate> targetCandidates = List.of(
            new PromotionConnectionCandidate(91L, "Sheets"), new PromotionConnectionCandidate(92L, "Other Sheets"));

        List<PromotionConnectionMapping> connectionMappings = PromotionPreviews.connectionMappings(
            List.of(new SourceBinding("uuid-1", "Orders", "googleSheets_1", "connectionId", 11L)),
            new ExistingTargetConnectionMap(), connectionService,
            connection -> connection.getId() == 11L ? targetCandidates : List.of());

        assertThat(connectionMappings)
            .singleElement()
            .extracting(PromotionConnectionMapping::targetCandidates)
            .isEqualTo(targetCandidates);
    }

    @Test
    void testTargetCandidatesAreLookedUpOncePerSourceConnectionAndFeedTheSuggestion() {
        when(connectionService.getConnections(List.of(11L)))
            .thenReturn(List.of(connection(11L, "Sheets", "googleSheets", 1)));

        AtomicInteger candidateLookups = new AtomicInteger();

        List<PromotionConnectionMapping> connectionMappings = PromotionPreviews.connectionMappings(
            List.of(new SourceBinding("uuid-1", "Orders", "googleSheets_1", "connectionId", 11L)),
            new ExistingTargetConnectionMap(), connectionService, connection -> {
                candidateLookups.incrementAndGet();

                return List.of(new PromotionConnectionCandidate(92L, "Sheets"));
            });

        assertThat(candidateLookups.get()).isEqualTo(1);
        assertThat(connectionMappings)
            .singleElement()
            .extracting(PromotionConnectionMapping::suggestedTargetConnectionId)
            .isEqualTo(92L);
    }

    private static Connection connection(long id, String name, String componentName, int connectionVersion) {
        Connection connection = new Connection();

        connection.setId(id);
        connection.setName(name);
        connection.setComponentName(componentName);
        connection.setConnectionVersion(connectionVersion);

        return connection;
    }
}
