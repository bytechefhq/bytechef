/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.promotion.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bytechef.ee.automation.promotion.contributor.EnvironmentPromotionContributor;
import com.bytechef.ee.automation.promotion.dto.EnvironmentPromotionPreview;
import com.bytechef.ee.automation.promotion.dto.EnvironmentPromotionResult;
import com.bytechef.ee.automation.promotion.dto.PromotionChange;
import com.bytechef.ee.automation.promotion.dto.PromotionChange.Kind;
import com.bytechef.ee.automation.promotion.dto.PromotionDependencies;
import com.bytechef.ee.automation.promotion.dto.PromotionDependency;
import com.bytechef.ee.automation.promotion.dto.PromotionDependencyResult;
import com.bytechef.ee.automation.promotion.exception.EnvironmentPromotionErrorType;
import com.bytechef.ee.automation.promotion.util.PromotionChangeHashes;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.configuration.service.EnvironmentService;
import com.bytechef.platform.constant.PlatformType;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class EnvironmentPromotionFacadeTest {

    private static final PromotionDependency EXISTING_TABLE_DEPENDENCY = new PromotionDependency(
        "DATA_TABLE", 11L, "orders", null);
    private static final String INACCESSIBLE_EXISTING_TABLE_WARNING =
        "You cannot edit data table \"orders\"; it is left as it is in the target environment.";
    private static final PromotionChange KNOWLEDGE_BASE_CHANGE = new PromotionChange(
        Kind.CREATE, "KNOWLEDGE_BASE", "Handbook", null, "Handbook", null, false);
    private static final PromotionDependency KNOWLEDGE_BASE_DEPENDENCY = new PromotionDependency(
        "KNOWLEDGE_BASE", 21L, "Handbook", "Knowledge base \"Handbook\" does not exist in Staging.");
    private static final PromotionChange ROOT_CHANGE = new PromotionChange(
        Kind.CREATE, "PROJECT_DEPLOYMENT", "chatgpt", null, "chatgpt", null, false);
    private static final PromotionChange TABLE_CHANGE = new PromotionChange(
        Kind.CREATE, "DATA_TABLE", "orders", null, "orders", null, false);
    private static final PromotionChange TABLE_COLUMN_DELETE = new PromotionChange(
        Kind.DELETE, "COLUMN", "total", "orders", "total", null, true);
    private static final PromotionDependency TABLE_DEPENDENCY = new PromotionDependency(
        "DATA_TABLE", 11L, "orders", "Data table \"orders\" does not exist in Staging.");
    private static final String UNRESOLVED_TABLE_WARNING =
        "Data table \"invoices\" does not exist in Staging; promote it before enabling this deployment.";

    private final EnvironmentService environmentService = () -> List.of(Environment.values());

    @Test
    void testPreviewMergesDependencyChangesAndWarnings() {
        EnvironmentPromotionContributor rootContributor = rootContributor(List.of(TABLE_DEPENDENCY));
        EnvironmentPromotionContributor dataTableContributor = dependencyContributor(
            "DATA_TABLE", 11L, List.of(TABLE_CHANGE, TABLE_COLUMN_DELETE), List.of("rows are not promoted"));

        EnvironmentPromotionPreview preview = newFacade(List.of(rootContributor, dataTableContributor))
            .preview("PROJECT_DEPLOYMENT", 1L, 0L, 1L);

        assertThat(preview.changes()).containsExactly(ROOT_CHANGE, TABLE_CHANGE, TABLE_COLUMN_DELETE);
        assertThat(preview.warnings()).containsExactly("root", "Data table \"orders\": rows are not promoted");
        assertThat(preview.destructiveChangesHash())
            .isEqualTo(
                PromotionChangeHashes.destructiveChangesHash(
                    List.of(ROOT_CHANGE, TABLE_CHANGE, TABLE_COLUMN_DELETE)));
        assertThat(preview.resourceType()).isEqualTo("PROJECT_DEPLOYMENT");
    }

    @Test
    void testPreviewSkipsDependencyTypeWithoutContributor() {
        EnvironmentPromotionContributor rootContributor = rootContributor(List.of(KNOWLEDGE_BASE_DEPENDENCY));

        EnvironmentPromotionPreview preview = newFacade(List.of(rootContributor))
            .preview("PROJECT_DEPLOYMENT", 1L, 0L, 1L);

        assertThat(preview.changes()).containsExactly(ROOT_CHANGE);
        assertThat(preview.warnings())
            .containsExactly("root", "Knowledge base \"Handbook\" does not exist in Staging.");
    }

    @Test
    void testPreviewOrdersDataTablesBeforeKnowledgeBases() {
        EnvironmentPromotionContributor rootContributor = rootContributor(
            List.of(KNOWLEDGE_BASE_DEPENDENCY, TABLE_DEPENDENCY));
        EnvironmentPromotionContributor dataTableContributor = dependencyContributor(
            "DATA_TABLE", 11L, List.of(TABLE_CHANGE), List.of());
        EnvironmentPromotionContributor knowledgeBaseContributor = dependencyContributor(
            "KNOWLEDGE_BASE", 21L, List.of(KNOWLEDGE_BASE_CHANGE), List.of());

        EnvironmentPromotionPreview preview = newFacade(
            List.of(rootContributor, knowledgeBaseContributor, dataTableContributor))
                .preview("PROJECT_DEPLOYMENT", 1L, 0L, 1L);

        assertThat(preview.changes()).containsExactly(ROOT_CHANGE, TABLE_CHANGE, KNOWLEDGE_BASE_CHANGE);
    }

    @Test
    void testPreviewWarnsWhenADependencyIsNotAccessible() {
        EnvironmentPromotionContributor rootContributor = rootContributor(List.of(TABLE_DEPENDENCY));
        EnvironmentPromotionContributor dataTableContributor = mockContributor("DATA_TABLE");

        when(dataTableContributor.preview(11L, Environment.DEVELOPMENT, Environment.STAGING))
            .thenThrow(new AccessDeniedException("Access Denied"));

        EnvironmentPromotionPreview preview = newFacade(List.of(rootContributor, dataTableContributor))
            .preview("PROJECT_DEPLOYMENT", 1L, 0L, 1L);

        assertThat(preview.changes()).containsExactly(ROOT_CHANGE);
        assertThat(preview.warnings())
            .containsExactly(
                "root", "You cannot promote data table \"orders\"; the promotion will fail.",
                "Data table \"orders\" does not exist in Staging.");
    }

    @Test
    void testPreviewTurnsADependencyConfigurationErrorIntoAWarning() {
        EnvironmentPromotionContributor rootContributor = rootContributor(List.of(TABLE_DEPENDENCY));
        EnvironmentPromotionContributor dataTableContributor = mockContributor("DATA_TABLE");

        when(dataTableContributor.preview(11L, Environment.DEVELOPMENT, Environment.STAGING))
            .thenThrow(
                new ConfigurationException(
                    "Data table has no columns", EnvironmentPromotionErrorType.UNSUPPORTED_RESOURCE_TYPE));

        EnvironmentPromotionPreview preview = newFacade(List.of(rootContributor, dataTableContributor))
            .preview("PROJECT_DEPLOYMENT", 1L, 0L, 1L);

        assertThat(preview.warnings())
            .contains("Data table \"orders\" cannot be promoted: Data table has no columns");
    }

    @Test
    void testPreviewListsADuplicatedDependencyChangeOnce() {
        EnvironmentPromotionContributor rootContributor = rootContributor(
            List.of(TABLE_DEPENDENCY, new PromotionDependency("DATA_TABLE", 12L, "customers", null)));
        EnvironmentPromotionContributor dataTableContributor = mockContributor("DATA_TABLE");

        stubPreview(dataTableContributor, "DATA_TABLE", 11L, List.of(TABLE_CHANGE), List.of());
        stubPreview(dataTableContributor, "DATA_TABLE", 12L, List.of(TABLE_CHANGE), List.of());

        EnvironmentPromotionPreview preview = newFacade(List.of(rootContributor, dataTableContributor))
            .preview("PROJECT_DEPLOYMENT", 1L, 0L, 1L);

        assertThat(preview.changes()).containsExactly(ROOT_CHANGE, TABLE_CHANGE);
    }

    @Test
    void testPromotePromotesDependenciesBeforeTheRoot() {
        EnvironmentPromotionContributor rootContributor = rootContributor(
            List.of(KNOWLEDGE_BASE_DEPENDENCY, TABLE_DEPENDENCY));
        EnvironmentPromotionContributor dataTableContributor = dependencyContributor(
            "DATA_TABLE", 11L, List.of(TABLE_CHANGE), List.of());
        EnvironmentPromotionContributor knowledgeBaseContributor = dependencyContributor(
            "KNOWLEDGE_BASE", 21L, List.of(KNOWLEDGE_BASE_CHANGE), List.of());

        stubPromote(rootContributor, 1L, Map.of(10L, 20L), List.of());
        stubPromote(dataTableContributor, 11L, Map.of(), List.of());
        stubPromote(knowledgeBaseContributor, 21L, Map.of(), List.of());

        EnvironmentPromotionFacadeImpl environmentPromotionFacade = newFacade(
            List.of(rootContributor, dataTableContributor, knowledgeBaseContributor));

        EnvironmentPromotionPreview preview = environmentPromotionFacade.preview("PROJECT_DEPLOYMENT", 1L, 0L, 1L);

        EnvironmentPromotionResult result = environmentPromotionFacade.promote(
            "PROJECT_DEPLOYMENT", 1L, 0L, 1L, Map.of(10L, 20L), preview.destructiveChangesHash());

        InOrder inOrder = inOrder(dataTableContributor, knowledgeBaseContributor, rootContributor);

        inOrder.verify(dataTableContributor)
            .promote(11L, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null);
        inOrder.verify(knowledgeBaseContributor)
            .promote(21L, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null);
        inOrder.verify(rootContributor)
            .promote(1L, Environment.DEVELOPMENT, Environment.STAGING, Map.of(10L, 20L), null);

        assertThat(result.targetId()).isEqualTo(1001L);
        assertThat(result.promotedDependencies()).containsExactly("DATA_TABLE:11", "KNOWLEDGE_BASE:21");
    }

    @Test
    void testPromoteRejectsStaleDependencyChangesBeforeAnyWrite() {
        EnvironmentPromotionContributor rootContributor = rootContributor(List.of(TABLE_DEPENDENCY));
        EnvironmentPromotionContributor dataTableContributor = dependencyContributor(
            "DATA_TABLE", 11L, List.of(TABLE_CHANGE), List.of());

        EnvironmentPromotionFacadeImpl environmentPromotionFacade = newFacade(
            List.of(rootContributor, dataTableContributor));

        String staleHash = environmentPromotionFacade.preview("PROJECT_DEPLOYMENT", 1L, 0L, 1L)
            .destructiveChangesHash();

        stubPreview(dataTableContributor, "DATA_TABLE", 11L, List.of(TABLE_CHANGE, TABLE_COLUMN_DELETE), List.of());

        assertThatThrownBy(
            () -> environmentPromotionFacade.promote("PROJECT_DEPLOYMENT", 1L, 0L, 1L, Map.of(), staleHash))
                .isInstanceOf(ConfigurationException.class)
                .extracting(exception -> ((ConfigurationException) exception).getErrorKey())
                .isEqualTo(EnvironmentPromotionErrorType.PROMOTION_PREVIEW_STALE.getErrorKey());

        verify(dataTableContributor, never()).promote(anyLong(), any(), any(), anyMap(), any());
        verify(rootContributor, never()).promote(anyLong(), any(), any(), anyMap(), any());
    }

    @Test
    void testPromoteWithDependenciesRejectsStaleFingerprintsOfTheRootBeforeAnyWrite() {
        EnvironmentPromotionContributor rootContributor = rootContributor(List.of(TABLE_DEPENDENCY));
        EnvironmentPromotionContributor dataTableContributor = dependencyContributor(
            "DATA_TABLE", 11L, List.of(TABLE_CHANGE), List.of());

        stubRootPreview(rootContributor, List.of("App|app-uuid|off"));

        EnvironmentPromotionFacadeImpl environmentPromotionFacade = newFacade(
            List.of(rootContributor, dataTableContributor));

        EnvironmentPromotionPreview preview = environmentPromotionFacade.preview("PROJECT_DEPLOYMENT", 1L, 0L, 1L);

        String staleHash = preview.destructiveChangesHash();

        stubRootPreview(rootContributor, List.of("App|app-uuid|on"));

        assertThatThrownBy(
            () -> environmentPromotionFacade.promote("PROJECT_DEPLOYMENT", 1L, 0L, 1L, Map.of(), staleHash))
                .isInstanceOf(ConfigurationException.class)
                .extracting(exception -> ((ConfigurationException) exception).getErrorKey())
                .isEqualTo(EnvironmentPromotionErrorType.PROMOTION_PREVIEW_STALE.getErrorKey());

        verify(dataTableContributor, never()).promote(anyLong(), any(), any(), anyMap(), any());
        verify(rootContributor, never()).promote(anyLong(), any(), any(), anyMap(), any());
    }

    @Test
    void testPromoteAppendsDependencyWarningsToTheResult() {
        EnvironmentPromotionContributor rootContributor = rootContributor(List.of(TABLE_DEPENDENCY));
        EnvironmentPromotionContributor dataTableContributor = dependencyContributor(
            "DATA_TABLE", 11L, List.of(TABLE_CHANGE), List.of());

        stubPromote(rootContributor, 1L, Map.of(), List.of("root promoted"));
        stubPromote(dataTableContributor, 11L, Map.of(), List.of("rows are not promoted"));

        EnvironmentPromotionResult result = newFacade(List.of(rootContributor, dataTableContributor))
            .promote("PROJECT_DEPLOYMENT", 1L, 0L, 1L, Map.of(), null);

        assertThat(result.warnings())
            .containsExactly("root promoted", "Data table \"orders\": rows are not promoted");
    }

    @Test
    void testPromoteFailsWhenADependencyIsNotAccessible() {
        EnvironmentPromotionContributor rootContributor = rootContributor(List.of(TABLE_DEPENDENCY));
        EnvironmentPromotionContributor dataTableContributor = mockContributor("DATA_TABLE");

        when(dataTableContributor.preview(11L, Environment.DEVELOPMENT, Environment.STAGING))
            .thenThrow(new AccessDeniedException("Access Denied"));

        EnvironmentPromotionFacadeImpl environmentPromotionFacade = newFacade(
            List.of(rootContributor, dataTableContributor));

        assertThatThrownBy(
            () -> environmentPromotionFacade.promote("PROJECT_DEPLOYMENT", 1L, 0L, 1L, Map.of(), null))
                .isInstanceOf(AccessDeniedException.class);

        verify(rootContributor, never()).promote(anyLong(), any(), any(), anyMap(), any());
    }

    @Test
    void testPromoteWithoutPromotableDependenciesPassesTheHashToTheRoot() {
        EnvironmentPromotionContributor rootContributor = rootContributor(List.of(KNOWLEDGE_BASE_DEPENDENCY));

        when(
            rootContributor.promote(1L, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), "expected-hash"))
                .thenReturn(new EnvironmentPromotionResult(1001L, true, null, List.of(), List.of()));

        EnvironmentPromotionResult result = newFacade(List.of(rootContributor))
            .promote("PROJECT_DEPLOYMENT", 1L, 0L, 1L, Map.of(), "expected-hash");

        assertThat(result.warnings()).containsExactly("Knowledge base \"Handbook\" does not exist in Staging.");
        assertThat(result.promotedDependencies()).isEmpty();
    }

    @Test
    void testPromoteSkipsAnUnchangedDependency() {
        EnvironmentPromotionContributor rootContributor = rootContributor(List.of(EXISTING_TABLE_DEPENDENCY));
        EnvironmentPromotionContributor dataTableContributor = mockContributor("DATA_TABLE");

        stubUnchangedPreview(dataTableContributor, 11L);
        stubPromote(rootContributor, 1L, Map.of(), List.of());

        EnvironmentPromotionResult result = newFacade(List.of(rootContributor, dataTableContributor))
            .promote("PROJECT_DEPLOYMENT", 1L, 0L, 1L, Map.of(), null);

        verify(dataTableContributor, never()).promote(anyLong(), any(), any(), anyMap(), any());
        assertThat(result.promotedDependencies()).isEmpty();
    }

    @Test
    void testPromoteLeavesAnInaccessibleDependencyThatExistsInTheTarget() {
        EnvironmentPromotionContributor rootContributor = rootContributor(List.of(EXISTING_TABLE_DEPENDENCY));
        EnvironmentPromotionContributor dataTableContributor = mockContributor("DATA_TABLE");

        when(dataTableContributor.preview(11L, Environment.DEVELOPMENT, Environment.STAGING))
            .thenThrow(new AccessDeniedException("Access Denied"));

        stubPromote(rootContributor, 1L, Map.of(), List.of());

        EnvironmentPromotionResult result = newFacade(List.of(rootContributor, dataTableContributor))
            .promote("PROJECT_DEPLOYMENT", 1L, 0L, 1L, Map.of(), null);

        verify(dataTableContributor, never()).promote(anyLong(), any(), any(), anyMap(), any());
        assertThat(result.targetId()).isEqualTo(1001L);
        assertThat(result.warnings()).containsExactly(INACCESSIBLE_EXISTING_TABLE_WARNING);
    }

    @Test
    void testPreviewDoesNotFailAnInaccessibleDependencyThatExistsInTheTarget() {
        EnvironmentPromotionContributor rootContributor = rootContributor(List.of(EXISTING_TABLE_DEPENDENCY));
        EnvironmentPromotionContributor dataTableContributor = mockContributor("DATA_TABLE");

        when(dataTableContributor.preview(11L, Environment.DEVELOPMENT, Environment.STAGING))
            .thenThrow(new AccessDeniedException("Access Denied"));

        EnvironmentPromotionPreview preview = newFacade(List.of(rootContributor, dataTableContributor))
            .preview("PROJECT_DEPLOYMENT", 1L, 0L, 1L);

        assertThat(preview.warnings()).containsExactly("root", INACCESSIBLE_EXISTING_TABLE_WARNING);
    }

    @Test
    void testPreviewWithOnlySkippedDependenciesKeepsTheRootHash() {
        PromotionChange deletedWorkflow = new PromotionChange(
            Kind.DELETE, "WORKFLOW", "sync", "chatgpt", "sync", null, true);
        List<PromotionChange> rootChanges = List.of(deletedWorkflow, deletedWorkflow);
        EnvironmentPromotionContributor rootContributor = rootContributor(List.of(KNOWLEDGE_BASE_DEPENDENCY));

        stubPreview(rootContributor, "PROJECT_DEPLOYMENT", 1L, rootChanges, List.of("root"));

        EnvironmentPromotionPreview preview = newFacade(List.of(rootContributor))
            .preview("PROJECT_DEPLOYMENT", 1L, 0L, 1L);

        assertThat(preview.destructiveChangesHash())
            .isEqualTo(PromotionChangeHashes.destructiveChangesHash(rootChanges));
    }

    @Test
    void testPreviewAndPromoteAddUnresolvedDependencyWarnings() {
        EnvironmentPromotionContributor rootContributor = mockContributor("PROJECT_DEPLOYMENT");

        stubPreview(rootContributor, "PROJECT_DEPLOYMENT", 1L, List.of(ROOT_CHANGE), List.of("root"));
        stubPromote(rootContributor, 1L, Map.of(), List.of());

        when(rootContributor.dependencies(1L, Environment.DEVELOPMENT, Environment.STAGING))
            .thenReturn(new PromotionDependencies(List.of(), List.of(UNRESOLVED_TABLE_WARNING)));

        EnvironmentPromotionFacadeImpl environmentPromotionFacade = newFacade(List.of(rootContributor));

        EnvironmentPromotionPreview preview = environmentPromotionFacade.preview("PROJECT_DEPLOYMENT", 1L, 0L, 1L);
        EnvironmentPromotionResult result = environmentPromotionFacade.promote(
            "PROJECT_DEPLOYMENT", 1L, 0L, 1L, Map.of(), null);

        assertThat(preview.warnings()).containsExactly("root", UNRESOLVED_TABLE_WARNING);
        assertThat(result.warnings()).containsExactly(UNRESOLVED_TABLE_WARNING);
    }

    @Test
    void testPromoteRecordsItsMetricsOnlyAfterTheCommit() {
        SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();
        EnvironmentPromotionContributor rootContributor = rootContributor(List.of());

        stubPromote(rootContributor, 1L, Map.of(), List.of());

        TransactionSynchronizationManager.initSynchronization();

        try {
            newFacade(List.of(rootContributor), meterRegistry)
                .promote("PROJECT_DEPLOYMENT", 1L, 0L, 1L, Map.of(), null);

            assertThat(meterRegistry.find("bytechef_environment_promotion")
                .counter()).isNull();

            for (TransactionSynchronization synchronization : TransactionSynchronizationManager.getSynchronizations()) {
                synchronization.afterCompletion(TransactionSynchronization.STATUS_COMMITTED);
            }
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }

        assertThat(meterRegistry.get("bytechef_environment_promotion")
            .tag("outcome", "created")
            .counter()
            .count()).isEqualTo(1.0);
    }

    @Test
    void testPromoteRecordsAFailureWhenTheCommitFails() {
        SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();
        EnvironmentPromotionContributor rootContributor = rootContributor(List.of());

        stubPromote(rootContributor, 1L, Map.of(), List.of());

        TransactionSynchronizationManager.initSynchronization();

        try {
            newFacade(List.of(rootContributor), meterRegistry)
                .promote("PROJECT_DEPLOYMENT", 1L, 0L, 1L, Map.of(), null);

            for (TransactionSynchronization synchronization : TransactionSynchronizationManager.getSynchronizations()) {
                synchronization.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);
            }
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }

        assertThat(meterRegistry.find("bytechef_environment_promotion")
            .tag("outcome", "created")
            .counter()).isNull();
        assertThat(meterRegistry.get("bytechef_environment_promotion")
            .tag("outcome", "failed")
            .counter()
            .count()).isEqualTo(1.0);
    }

    @Test
    void testDependencyOrderComesFromTheContributor() {
        PromotionDependency ledgerDependency = new PromotionDependency("LEDGER", 31L, "ledger", null);
        PromotionDependency reportDependency = new PromotionDependency("REPORT", 41L, "report", null);
        EnvironmentPromotionContributor rootContributor = rootContributor(
            List.of(reportDependency, ledgerDependency));
        EnvironmentPromotionContributor ledgerContributor = dependencyContributor(
            "LEDGER", 31L, List.of(TABLE_CHANGE), List.of());
        EnvironmentPromotionContributor reportContributor = dependencyContributor(
            "REPORT", 41L, List.of(KNOWLEDGE_BASE_CHANGE), List.of());

        when(ledgerContributor.dependencyOrder()).thenReturn(5);
        when(reportContributor.dependencyOrder()).thenReturn(9);

        EnvironmentPromotionPreview preview = newFacade(
            List.of(rootContributor, reportContributor, ledgerContributor))
                .preview("PROJECT_DEPLOYMENT", 1L, 0L, 1L);

        assertThat(preview.changes()).containsExactly(ROOT_CHANGE, TABLE_CHANGE, KNOWLEDGE_BASE_CHANGE);
    }

    @Test
    void testPreviewLeavesOutTheWarningsOfALinkedTableAnotherDependencyPullsIn() {
        PromotionChange parcelsChange = new PromotionChange(
            Kind.CREATE, "DATA_TABLE", "parcels", null, "parcels", null, false);
        EnvironmentPromotionContributor rootContributor = rootContributor(
            List.of(new PromotionDependency("DATA_TABLE", 12L, "parcels", null), TABLE_DEPENDENCY));
        EnvironmentPromotionContributor dataTableContributor = mockContributor("DATA_TABLE");

        stubPreview(
            dataTableContributor, "DATA_TABLE", 12L, List.of(parcelsChange),
            List.of("The data table is created empty in Staging; rows are not promoted."));
        stubPreview(
            dataTableContributor, "DATA_TABLE", 11L, List.of(TABLE_CHANGE, parcelsChange),
            List.of("Linked data table 'parcels' does not exist in Staging and will be created empty."));

        EnvironmentPromotionPreview preview = newFacade(List.of(rootContributor, dataTableContributor))
            .preview("PROJECT_DEPLOYMENT", 1L, 0L, 1L);

        assertThat(preview.warnings())
            .containsExactly(
                "root",
                "Data table \"orders\": Linked data table 'parcels' does not exist in Staging and will be created " +
                    "empty.");
    }

    @Test
    void testPromoteDependenciesPromotesThemWithoutARoot() {
        EnvironmentPromotionContributor dataTableContributor = dependencyContributor(
            "DATA_TABLE", 11L, List.of(TABLE_CHANGE), List.of());

        stubPromote(dataTableContributor, 11L, Map.of(), List.of("rows are not promoted"));

        PromotionDependencyResult result = newFacade(List.of(dataTableContributor))
            .promoteDependencies(List.of(TABLE_DEPENDENCY, KNOWLEDGE_BASE_DEPENDENCY), 0L, 1L);

        assertThat(result.promotedDependencies()).containsExactly("DATA_TABLE:11");
        assertThat(result.warnings())
            .containsExactly(
                "Data table \"orders\": rows are not promoted",
                "Knowledge base \"Handbook\" does not exist in Staging.");
    }

    @Test
    void testPromoteDependenciesFailsWhenADependencyIsNotAccessible() {
        EnvironmentPromotionContributor dataTableContributor = mockContributor("DATA_TABLE");

        when(dataTableContributor.preview(11L, Environment.DEVELOPMENT, Environment.STAGING))
            .thenThrow(new AccessDeniedException("Access Denied"));

        EnvironmentPromotionFacadeImpl environmentPromotionFacade = newFacade(List.of(dataTableContributor));

        assertThatThrownBy(
            () -> environmentPromotionFacade.promoteDependencies(List.of(TABLE_DEPENDENCY), 0L, 1L))
                .isInstanceOf(AccessDeniedException.class);

        verify(dataTableContributor, never()).promote(anyLong(), any(), any(), anyMap(), any());
    }

    @Test
    void testDuplicateResourceTypeFailsConstruction() {
        List<EnvironmentPromotionContributor> contributors = List.of(
            new FirstDataTableContributor(), new SecondDataTableContributor());

        assertThatThrownBy(() -> newFacade(contributors))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining(FirstDataTableContributor.class.getName())
            .hasMessageContaining(SecondDataTableContributor.class.getName());
    }

    @Test
    void testUnknownResourceTypeFails() {
        EnvironmentPromotionFacadeImpl environmentPromotionFacade = newFacade(List.of(new RecordingContributor()));

        assertThatThrownBy(() -> environmentPromotionFacade.preview("FOO", 7L, 0L, 1L))
            .isInstanceOf(ConfigurationException.class)
            .hasMessage("No promotion contributor registered for resource type FOO");
    }

    @Test
    void testDispatchesWithBothEnvironments() {
        RecordingContributor recordingContributor = new RecordingContributor();

        EnvironmentPromotionFacadeImpl environmentPromotionFacade = newFacade(List.of(recordingContributor));

        environmentPromotionFacade.preview("X", 7L, 0L, 1L);

        assertThat(recordingContributor.sourceId).isEqualTo(7L);
        assertThat(recordingContributor.sourceEnvironment).isEqualTo(Environment.DEVELOPMENT);
        assertThat(recordingContributor.targetEnvironment).isEqualTo(Environment.STAGING);
    }

    @Test
    void testPromoteDispatchesWithBothEnvironments() {
        RecordingContributor recordingContributor = new RecordingContributor();

        EnvironmentPromotionFacadeImpl environmentPromotionFacade = newFacade(List.of(recordingContributor));

        environmentPromotionFacade.promote("X", 7L, 1L, 2L, Map.of(10L, 20L), null);

        assertThat(recordingContributor.sourceId).isEqualTo(7L);
        assertThat(recordingContributor.sourceEnvironment).isEqualTo(Environment.STAGING);
        assertThat(recordingContributor.targetEnvironment).isEqualTo(Environment.PRODUCTION);
        assertThat(recordingContributor.connectionMappings).isEqualTo(Map.of(10L, 20L));
    }

    @Test
    void testPromotePassesExpectedHashToContributor() {
        RecordingContributor recordingContributor = new RecordingContributor();

        EnvironmentPromotionFacadeImpl environmentPromotionFacade = newFacade(List.of(recordingContributor));

        environmentPromotionFacade.promote("X", 7L, 1L, 2L, Map.of(), "expected-hash");

        assertThat(recordingContributor.expectedDestructiveChangesHash).isEqualTo("expected-hash");
    }

    @Test
    void testLinkDispatchesWithTheSourceEnvironment() {
        RecordingContributor recordingContributor = new RecordingContributor();

        EnvironmentPromotionFacadeImpl environmentPromotionFacade = newFacade(List.of(recordingContributor));

        environmentPromotionFacade.link("X", 7L, 0L, 70L);

        assertThat(recordingContributor.sourceId).isEqualTo(7L);
        assertThat(recordingContributor.sourceEnvironment).isEqualTo(Environment.DEVELOPMENT);
        assertThat(recordingContributor.linkedTargetId).isEqualTo(70L);
    }

    @Test
    void testLinkOfAResourceTypeWithoutLinkingFails() {
        EnvironmentPromotionFacadeImpl environmentPromotionFacade = newFacade(List.of(new NonLinkingContributor()));

        assertThatThrownBy(() -> environmentPromotionFacade.link("NON_LINKING", 7L, 0L, 70L))
            .isInstanceOf(ConfigurationException.class)
            .extracting(exception -> ((ConfigurationException) exception).getErrorKey())
            .isEqualTo(EnvironmentPromotionErrorType.LINK_NOT_SUPPORTED.getErrorKey());
    }

    @Test
    void testLinkCandidatesOfAResourceTypeWithoutLinkingAreEmpty() {
        EnvironmentPromotionFacadeImpl environmentPromotionFacade = newFacade(List.of(new NonLinkingContributor()));

        assertThat(environmentPromotionFacade.linkCandidates("NON_LINKING", 7L, 0L, 1L)).isEmpty();
    }

    @Test
    void testPreviewPassesParametersToTheContributor() {
        ParameterAwareContributor contributor = new ParameterAwareContributor();

        EnvironmentPromotionFacadeImpl environmentPromotionFacade = newFacade(List.of(contributor));

        environmentPromotionFacade.preview("PARAMETERS", 7L, 0L, 1L, Map.of("appVersionId", "7"));

        assertThat(contributor.previewParameters).isEqualTo(Map.of("appVersionId", "7"));
        assertThat(contributor.sourceId).isEqualTo(7L);
        assertThat(contributor.sourceEnvironment).isEqualTo(Environment.DEVELOPMENT);
        assertThat(contributor.targetEnvironment).isEqualTo(Environment.STAGING);
    }

    @Test
    void testPromotePassesParametersToTheContributor() {
        ParameterAwareContributor contributor = new ParameterAwareContributor();

        EnvironmentPromotionFacadeImpl environmentPromotionFacade = newFacade(List.of(contributor));

        environmentPromotionFacade.promote(
            "PARAMETERS", 7L, 1L, 2L, Map.of(10L, 20L), "expected-hash", Map.of("appVersionId", "7"));

        assertThat(contributor.promoteParameters).isEqualTo(Map.of("appVersionId", "7"));
        assertThat(contributor.connectionMappings).isEqualTo(Map.of(10L, 20L));
        assertThat(contributor.expectedDestructiveChangesHash).isEqualTo("expected-hash");
    }

    @Test
    void testOldSignaturesReachTheContributorWithoutParameters() {
        ParameterAwareContributor contributor = new ParameterAwareContributor();

        EnvironmentPromotionFacadeImpl environmentPromotionFacade = newFacade(List.of(contributor));

        environmentPromotionFacade.preview("PARAMETERS", 7L, 0L, 1L);
        environmentPromotionFacade.promote("PARAMETERS", 7L, 1L, 2L, Map.of(), null);

        assertThat(contributor.legacyPreviewCalls).isEqualTo(1);
        assertThat(contributor.legacyPromoteCalls).isEqualTo(1);
        assertThat(contributor.previewParameters).isNull();
        assertThat(contributor.promoteParameters).isNull();
    }

    @Test
    void testEmptyParametersReachTheContributorThroughItsGuardedForms() {
        ParameterAwareContributor contributor = new ParameterAwareContributor();

        EnvironmentPromotionFacadeImpl environmentPromotionFacade = newFacade(List.of(contributor));

        environmentPromotionFacade.preview("PARAMETERS", 7L, 0L, 1L, Map.of());
        environmentPromotionFacade.promote("PARAMETERS", 7L, 1L, 2L, Map.of(), null, Map.of());

        assertThat(contributor.legacyPreviewCalls).isEqualTo(1);
        assertThat(contributor.legacyPromoteCalls).isEqualTo(1);
    }

    @Test
    void testContributorWithoutParameterSupportRejectsParameters() {
        RecordingContributor recordingContributor = new RecordingContributor();

        EnvironmentPromotionFacadeImpl environmentPromotionFacade = newFacade(List.of(recordingContributor));

        assertThatThrownBy(() -> environmentPromotionFacade.preview("X", 7L, 0L, 1L, Map.of("appVersionId", "7")))
            .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(
            () -> environmentPromotionFacade.promote("X", 7L, 1L, 2L, Map.of(), null, Map.of("appVersionId", "7")))
                .isInstanceOf(IllegalStateException.class);

        assertThat(recordingContributor.sourceEnvironment).isNull();
    }

    @Test
    void testSameSourceAndTargetEnvironmentFails() {
        RecordingContributor recordingContributor = new RecordingContributor();

        EnvironmentPromotionFacadeImpl environmentPromotionFacade = newFacade(List.of(recordingContributor));

        assertThatThrownBy(() -> environmentPromotionFacade.preview("X", 7L, 1L, 1L))
            .isInstanceOf(ConfigurationException.class)
            .extracting(exception -> ((ConfigurationException) exception).getErrorKey())
            .isEqualTo(EnvironmentPromotionErrorType.SAME_ENVIRONMENT.getErrorKey());

        assertThat(recordingContributor.sourceEnvironment).isNull();
    }

    @Test
    void testPromoteToTheSameEnvironmentFails() {
        RecordingContributor recordingContributor = new RecordingContributor();

        EnvironmentPromotionFacadeImpl environmentPromotionFacade = newFacade(List.of(recordingContributor));

        assertThatThrownBy(() -> environmentPromotionFacade.promote("X", 7L, 2L, 2L, Map.of(), null))
            .isInstanceOf(ConfigurationException.class)
            .extracting(exception -> ((ConfigurationException) exception).getErrorKey())
            .isEqualTo(EnvironmentPromotionErrorType.SAME_ENVIRONMENT.getErrorKey());

        assertThat(recordingContributor.sourceEnvironment).isNull();
    }

    @Test
    void testUnknownSourceEnvironmentFails() {
        RecordingContributor recordingContributor = new RecordingContributor();

        EnvironmentPromotionFacadeImpl environmentPromotionFacade = newFacade(List.of(recordingContributor));

        assertThatThrownBy(() -> environmentPromotionFacade.preview("X", 7L, 99L, 1L))
            .isInstanceOf(ConfigurationException.class)
            .extracting(exception -> ((ConfigurationException) exception).getErrorKey())
            .isEqualTo(EnvironmentPromotionErrorType.ENVIRONMENT_NOT_AVAILABLE.getErrorKey());

        assertThat(recordingContributor.sourceEnvironment).isNull();
    }

    @Test
    void testUnknownTargetEnvironmentFails() {
        RecordingContributor recordingContributor = new RecordingContributor();

        EnvironmentPromotionFacadeImpl environmentPromotionFacade = newFacade(List.of(recordingContributor));

        assertThatThrownBy(() -> environmentPromotionFacade.promote("X", 7L, 0L, 99L, Map.of(), null))
            .isInstanceOf(ConfigurationException.class)
            .extracting(exception -> ((ConfigurationException) exception).getErrorKey())
            .isEqualTo(EnvironmentPromotionErrorType.ENVIRONMENT_NOT_AVAILABLE.getErrorKey());

        assertThat(recordingContributor.sourceEnvironment).isNull();
    }

    @SuppressWarnings("unchecked")
    private EnvironmentPromotionFacadeImpl newFacade(List<EnvironmentPromotionContributor> contributors) {
        return newFacade(contributors, null);
    }

    @SuppressWarnings("unchecked")
    private EnvironmentPromotionFacadeImpl newFacade(
        List<EnvironmentPromotionContributor> contributors, @Nullable MeterRegistry meterRegistry) {

        ObjectProvider<MeterRegistry> meterRegistryProvider = mock(ObjectProvider.class);

        when(meterRegistryProvider.getIfAvailable()).thenReturn(meterRegistry);

        return new EnvironmentPromotionFacadeImpl(environmentService, contributors, meterRegistryProvider);
    }

    private static EnvironmentPromotionContributor dependencyContributor(
        String resourceType, long sourceId, List<PromotionChange> changes, List<String> warnings) {

        EnvironmentPromotionContributor contributor = mockContributor(resourceType);

        stubPreview(contributor, resourceType, sourceId, changes, warnings);

        return contributor;
    }

    private static EnvironmentPromotionContributor mockContributor(String resourceType) {
        EnvironmentPromotionContributor contributor = mock(EnvironmentPromotionContributor.class);

        when(contributor.getResourceType()).thenReturn(resourceType);
        when(contributor.getPlatformType()).thenReturn(PlatformType.AUTOMATION);
        when(contributor.dependencyOrder()).thenReturn("KNOWLEDGE_BASE".equals(resourceType) ? 1 : 0);

        return contributor;
    }

    private static EnvironmentPromotionContributor rootContributor(List<PromotionDependency> dependencies) {
        EnvironmentPromotionContributor contributor = mockContributor("PROJECT_DEPLOYMENT");

        stubPreview(contributor, "PROJECT_DEPLOYMENT", 1L, List.of(ROOT_CHANGE), List.of("root"));

        when(contributor.dependencies(1L, Environment.DEVELOPMENT, Environment.STAGING))
            .thenReturn(new PromotionDependencies(dependencies, List.of()));

        return contributor;
    }

    private static void stubUnchangedPreview(EnvironmentPromotionContributor contributor, long sourceId) {
        when(contributor.preview(sourceId, Environment.DEVELOPMENT, Environment.STAGING))
            .thenReturn(
                new EnvironmentPromotionPreview(
                    "DATA_TABLE", sourceId, Environment.DEVELOPMENT, Environment.STAGING, sourceId, "orders",
                    List.of(), List.of(), List.of(), PromotionChangeHashes.destructiveChangesHash(List.of())));
    }

    private static void stubPromote(
        EnvironmentPromotionContributor contributor, long sourceId, Map<Long, Long> connectionMappings,
        List<String> warnings) {

        when(contributor.promote(sourceId, Environment.DEVELOPMENT, Environment.STAGING, connectionMappings, null))
            .thenReturn(new EnvironmentPromotionResult(1000L + sourceId, true, null, List.of(), warnings));
    }

    private static void stubPreview(
        EnvironmentPromotionContributor contributor, String resourceType, long sourceId,
        List<PromotionChange> changes, List<String> warnings) {

        when(contributor.preview(sourceId, Environment.DEVELOPMENT, Environment.STAGING))
            .thenReturn(
                new EnvironmentPromotionPreview(
                    resourceType, sourceId, Environment.DEVELOPMENT, Environment.STAGING, null, null, List.of(),
                    warnings, changes, PromotionChangeHashes.destructiveChangesHash(changes)));
    }

    private static void stubRootPreview(EnvironmentPromotionContributor contributor, List<String> fingerprints) {
        List<PromotionChange> changes = List.of(ROOT_CHANGE);

        when(contributor.preview(1L, Environment.DEVELOPMENT, Environment.STAGING))
            .thenReturn(
                new EnvironmentPromotionPreview(
                    "PROJECT_DEPLOYMENT", 1L, Environment.DEVELOPMENT, Environment.STAGING, null, null, List.of(),
                    List.of(), changes, PromotionChangeHashes.destructiveChangesHash(changes, fingerprints)));
    }

    private static class RecordingContributor implements EnvironmentPromotionContributor {

        private Map<Long, Long> connectionMappings;
        private String expectedDestructiveChangesHash;
        private long linkedTargetId;
        private long sourceId;
        private Environment sourceEnvironment;
        private Environment targetEnvironment;

        @Override
        public String getResourceType() {
            return "X";
        }

        @Override
        public PlatformType getPlatformType() {
            return PlatformType.AUTOMATION;
        }

        @Override
        public EnvironmentPromotionPreview preview(
            long sourceId, Environment sourceEnvironment, Environment targetEnvironment) {

            this.sourceId = sourceId;
            this.sourceEnvironment = sourceEnvironment;
            this.targetEnvironment = targetEnvironment;

            return new EnvironmentPromotionPreview(
                "X", sourceId, sourceEnvironment, targetEnvironment, null, null, List.of(), List.of(),
                List.of(), "");
        }

        @Override
        public EnvironmentPromotionResult promote(
            long sourceId, Environment sourceEnvironment, Environment targetEnvironment,
            Map<Long, Long> connectionMappings, @Nullable String expectedDestructiveChangesHash) {

            this.connectionMappings = Map.copyOf(connectionMappings);
            this.expectedDestructiveChangesHash = expectedDestructiveChangesHash;
            this.sourceId = sourceId;
            this.sourceEnvironment = sourceEnvironment;
            this.targetEnvironment = targetEnvironment;

            return new EnvironmentPromotionResult(70L, true, null, List.of(), List.of());
        }

        @Override
        public void link(long sourceId, Environment sourceEnvironment, long targetId) {
            this.linkedTargetId = targetId;
            this.sourceEnvironment = sourceEnvironment;
            this.sourceId = sourceId;
        }
    }

    private static class ParameterAwareContributor implements EnvironmentPromotionContributor {

        private Map<Long, Long> connectionMappings;
        private String expectedDestructiveChangesHash;
        private int legacyPreviewCalls;
        private int legacyPromoteCalls;
        private Map<String, String> previewParameters;
        private Map<String, String> promoteParameters;
        private long sourceId;
        private Environment sourceEnvironment;
        private Environment targetEnvironment;

        @Override
        public String getResourceType() {
            return "PARAMETERS";
        }

        @Override
        public PlatformType getPlatformType() {
            return PlatformType.AUTOMATION;
        }

        @Override
        public EnvironmentPromotionPreview preview(
            long sourceId, Environment sourceEnvironment, Environment targetEnvironment) {

            legacyPreviewCalls++;

            return new EnvironmentPromotionPreview(
                "PARAMETERS", sourceId, sourceEnvironment, targetEnvironment, null, null, List.of(), List.of(),
                List.of(), "");
        }

        @Override
        public EnvironmentPromotionPreview preview(
            long sourceId, Environment sourceEnvironment, Environment targetEnvironment,
            Map<String, String> parameters) {

            this.previewParameters = Map.copyOf(parameters);
            this.sourceId = sourceId;
            this.sourceEnvironment = sourceEnvironment;
            this.targetEnvironment = targetEnvironment;

            return new EnvironmentPromotionPreview(
                "PARAMETERS", sourceId, sourceEnvironment, targetEnvironment, null, null, List.of(), List.of(),
                List.of(), "");
        }

        @Override
        public EnvironmentPromotionResult promote(
            long sourceId, Environment sourceEnvironment, Environment targetEnvironment,
            Map<Long, Long> connectionMappings, @Nullable String expectedDestructiveChangesHash) {

            legacyPromoteCalls++;

            return new EnvironmentPromotionResult(70L, true, null, List.of(), List.of());
        }

        @Override
        public EnvironmentPromotionResult promote(
            long sourceId, Environment sourceEnvironment, Environment targetEnvironment,
            Map<Long, Long> connectionMappings, @Nullable String expectedDestructiveChangesHash,
            Map<String, String> parameters) {

            this.connectionMappings = Map.copyOf(connectionMappings);
            this.expectedDestructiveChangesHash = expectedDestructiveChangesHash;
            this.promoteParameters = Map.copyOf(parameters);
            this.sourceId = sourceId;
            this.sourceEnvironment = sourceEnvironment;
            this.targetEnvironment = targetEnvironment;

            return new EnvironmentPromotionResult(70L, true, null, List.of(), List.of());
        }
    }

    private static class FirstDataTableContributor extends RecordingContributor {

        @Override
        public String getResourceType() {
            return "DATA_TABLE";
        }
    }

    private static class SecondDataTableContributor extends RecordingContributor {

        @Override
        public String getResourceType() {
            return "DATA_TABLE";
        }
    }

    private static class NonLinkingContributor implements EnvironmentPromotionContributor {

        @Override
        public String getResourceType() {
            return "NON_LINKING";
        }

        @Override
        public PlatformType getPlatformType() {
            return PlatformType.AUTOMATION;
        }

        @Override
        public EnvironmentPromotionPreview preview(
            long sourceId, Environment sourceEnvironment, Environment targetEnvironment) {

            throw new UnsupportedOperationException();
        }

        @Override
        public EnvironmentPromotionResult promote(
            long sourceId, Environment sourceEnvironment, Environment targetEnvironment,
            Map<Long, Long> connectionMappings, @Nullable String expectedDestructiveChangesHash) {

            throw new UnsupportedOperationException();
        }
    }
}
