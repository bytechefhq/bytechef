/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.data.table.promotion.contributor;

import static com.bytechef.ee.automation.promotion.test.assertion.PromotionContributorAssertions.assertPreAuthorize;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import com.bytechef.automation.configuration.domain.Project;
import com.bytechef.automation.configuration.domain.ProjectDeployment;
import com.bytechef.automation.configuration.domain.ProjectDeploymentWorkflow;
import com.bytechef.automation.configuration.domain.ProjectWorkflow;
import com.bytechef.automation.configuration.facade.ProjectDeploymentFacade;
import com.bytechef.automation.configuration.facade.ProjectFacade;
import com.bytechef.automation.configuration.facade.ProjectWorkflowFacade;
import com.bytechef.automation.configuration.promotion.ProjectDeploymentDependencyPromoter;
import com.bytechef.automation.configuration.promotion.ProjectDeploymentDependencyPromoter.PromotedDependencies;
import com.bytechef.automation.configuration.service.ProjectService;
import com.bytechef.automation.data.table.configuration.facade.WorkspaceDataTableFacade;
import com.bytechef.ee.automation.data.table.promotion.config.DataTablePromotionIntTestConfiguration;
import com.bytechef.ee.automation.data.table.promotion.exception.DataTablePromotionErrorType;
import com.bytechef.ee.automation.promotion.contributor.EnvironmentPromotionContributor;
import com.bytechef.ee.automation.promotion.dto.EnvironmentPromotionPreview;
import com.bytechef.ee.automation.promotion.dto.EnvironmentPromotionResult;
import com.bytechef.ee.automation.promotion.dto.PromotionChange;
import com.bytechef.ee.automation.promotion.exception.EnvironmentPromotionErrorType;
import com.bytechef.ee.automation.promotion.facade.EnvironmentPromotionFacade;
import com.bytechef.ee.automation.promotion.test.config.PromotionIntTestSharedMocks;
import com.bytechef.ee.automation.promotion.test.config.RecordingPermissionService;
import com.bytechef.ee.automation.promotion.test.config.RecordingPermissionService.ResourceScopeCheck;
import com.bytechef.ee.automation.promotion.util.PromotionChangeHashes;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.file.storage.domain.FileEntry;
import com.bytechef.platform.configuration.domain.Environment;
import com.bytechef.platform.data.table.configuration.domain.DataTableInfo;
import com.bytechef.platform.data.table.domain.ColumnSpec;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.platform.data.table.domain.DataTableFileUpload;
import com.bytechef.platform.data.table.domain.DataTableStoredUpload;
import com.bytechef.platform.data.table.domain.LinkDeleteRule;
import com.bytechef.platform.data.table.domain.LinkSpec;
import com.bytechef.platform.data.table.domain.NewDataTableFile;
import com.bytechef.platform.data.table.execution.domain.DataTableRow;
import com.bytechef.platform.data.table.file.facade.DataTableFileFacade;
import com.bytechef.platform.data.table.file.storage.DataTableFileStorage;
import com.bytechef.platform.security.constant.AuthorityConstants;
import com.bytechef.platform.workflow.execution.service.PrincipalJobService;
import com.bytechef.test.config.testcontainers.PostgreSQLContainerConfiguration;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.context.support.WithMockUser;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SpringBootTest(classes = DataTablePromotionIntTestConfiguration.class)
@Import(PostgreSQLContainerConfiguration.class)
@PromotionIntTestSharedMocks
@SuppressFBWarnings("SQL_INJECTION_SPRING_JDBC")
@WithMockUser(username = "admin@localhost.com", authorities = AuthorityConstants.ADMIN)
class DataTablePromotionContributorIntTest {

    private static final String PROJECT_DEPLOYMENT = "PROJECT_DEPLOYMENT";
    private static final String PERMISSION_EXPRESSION = "hasPermission(#sourceId, 'DataTable', 'DATA_TABLE_EDIT')";
    private static final long SOURCE_ENVIRONMENT_ID = Environment.DEVELOPMENT.ordinal();
    private static final long TARGET_ENVIRONMENT_ID = Environment.STAGING.ordinal();
    private static final long WORKSPACE_ID = 9301;

    @Autowired
    private DataTableFileFacade dataTableFileFacade;

    @Autowired
    private DataTableFileStorage dataTableFileStorage;

    @Autowired
    private EnvironmentPromotionContributor dataTablePromotionContributor;

    @Autowired
    private EnvironmentPromotionFacade environmentPromotionFacade;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PrincipalJobService principalJobService;

    @Autowired
    private ProjectDeploymentDependencyPromoter projectDeploymentDependencyPromoter;

    @Autowired
    private ProjectDeploymentFacade projectDeploymentFacade;

    @Autowired
    private ProjectFacade projectFacade;

    @Autowired
    private ProjectService projectService;

    @Autowired
    private ProjectWorkflowFacade projectWorkflowFacade;

    @Autowired
    private RecordingPermissionService permissionService;

    @Autowired
    private WorkspaceDataTableFacade workspaceDataTableFacade;

    @BeforeEach
    void beforeEach() {
        permissionService.reset();

        deleteTestProjects();
        deleteTestTables();

        jdbcTemplate.update("DELETE FROM workspace WHERE id = ?", WORKSPACE_ID);
        jdbcTemplate.update(
            "INSERT INTO workspace (id, name, created_date, created_by, last_modified_date, last_modified_by, " +
                "version) VALUES (?, ?, CURRENT_TIMESTAMP, 'test', CURRENT_TIMESTAMP, 'test', 0)",
            WORKSPACE_ID, "data-table-promotion-workspace");
    }

    @AfterEach
    void afterEach() {
        deleteTestProjects();
        deleteTestTables();

        jdbcTemplate.update("DELETE FROM workspace WHERE id = ?", WORKSPACE_ID);

        permissionService.reset();
    }

    @Test
    void testPromoteCreatesMissingDataTableWithTheDeployment() {
        long dataTableId = createTable("orders", SOURCE_ENVIRONMENT_ID, new ColumnSpec("title", ColumnType.STRING));
        long projectDeploymentId = createDataTableProjectDeployment("orders");

        EnvironmentPromotionPreview preview = environmentPromotionFacade.preview(
            PROJECT_DEPLOYMENT, projectDeploymentId, SOURCE_ENVIRONMENT_ID, TARGET_ENVIRONMENT_ID);

        assertThat(preview.changes())
            .extracting(PromotionChange::assetType)
            .contains("DATA_TABLE");

        EnvironmentPromotionResult result = environmentPromotionFacade.promote(
            PROJECT_DEPLOYMENT, projectDeploymentId, SOURCE_ENVIRONMENT_ID, TARGET_ENVIRONMENT_ID, Map.of(),
            preview.destructiveChangesHash());

        assertThat(tableExists(dataTableId, TARGET_ENVIRONMENT_ID)).isTrue();
        assertThat(targetColumns(dataTableId)).containsExactly(new ColumnSpec("title", ColumnType.STRING));
        assertThat(result.promotedDependencies()).containsExactly("DATA_TABLE:" + dataTableId);
        assertThat(countProjectDeployments(TARGET_ENVIRONMENT_ID)).isEqualTo(1);
    }

    @Test
    void testPromoteAddsNewColumnToExistingDataTable() {
        long dataTableId = createTable(
            "orders", SOURCE_ENVIRONMENT_ID, new ColumnSpec("title", ColumnType.STRING),
            new ColumnSpec("total", ColumnType.NUMBER));

        createTable("orders", TARGET_ENVIRONMENT_ID, new ColumnSpec("title", ColumnType.STRING));

        long projectDeploymentId = createDataTableProjectDeployment("orders");

        EnvironmentPromotionPreview preview = environmentPromotionFacade.preview(
            PROJECT_DEPLOYMENT, projectDeploymentId, SOURCE_ENVIRONMENT_ID, TARGET_ENVIRONMENT_ID);

        environmentPromotionFacade.promote(
            PROJECT_DEPLOYMENT, projectDeploymentId, SOURCE_ENVIRONMENT_ID, TARGET_ENVIRONMENT_ID, Map.of(),
            preview.destructiveChangesHash());

        assertThat(targetColumns(dataTableId)).containsExactly(
            new ColumnSpec("title", ColumnType.STRING), new ColumnSpec("total", ColumnType.NUMBER));
    }

    @Test
    void testPromoteDependenciesOfAProjectVersionCreatesItsDataTables() {
        long dataTableId = createTable("orders", SOURCE_ENVIRONMENT_ID, new ColumnSpec("title", ColumnType.STRING));
        long projectDeploymentId = createDataTableProjectDeployment("orders", "ghost");

        Long projectId = jdbcTemplate.queryForObject(
            "SELECT project_id FROM project_deployment WHERE id = ?", Long.class, projectDeploymentId);

        PromotedDependencies promotedDependencies = projectDeploymentDependencyPromoter.promoteDependencies(
            Objects.requireNonNull(projectId), 1, Environment.STAGING);

        assertThat(tableExists(dataTableId, TARGET_ENVIRONMENT_ID)).isTrue();
        assertThat(targetColumns(dataTableId)).containsExactly(new ColumnSpec("title", ColumnType.STRING));
        assertThat(promotedDependencies.promotedDependencies()).containsExactly("DATA_TABLE:" + dataTableId);
        assertThat(promotedDependencies.warnings())
            .contains("Data table \"ghost\" does not exist in Staging; promote it before enabling this deployment.");
    }

    @Test
    void testPromoteRollsBackWhenADependencyFails() {
        long ordersId = createTable("orders", SOURCE_ENVIRONMENT_ID, new ColumnSpec("title", ColumnType.STRING));

        long parcelsId = createTable("parcels", SOURCE_ENVIRONMENT_ID, new ColumnSpec("sent", ColumnType.BOOLEAN));

        createTable("parcels", TARGET_ENVIRONMENT_ID, new ColumnSpec("sent", ColumnType.DATE));

        long projectDeploymentId = createDataTableProjectDeployment("orders", "parcels");

        EnvironmentPromotionPreview preview = environmentPromotionFacade.preview(
            PROJECT_DEPLOYMENT, projectDeploymentId, SOURCE_ENVIRONMENT_ID, TARGET_ENVIRONMENT_ID);

        assertThat(preview.warnings()).noneMatch(warning -> warning.contains("cannot be promoted"));

        List<String> changedTableNames = preview.changes()
            .stream()
            .filter(change -> !PROJECT_DEPLOYMENT.equals(change.assetType()))
            .map(change -> change.parentName() == null ? change.name() : change.parentName())
            .toList();

        assertThat(changedTableNames.indexOf("orders")).isNotNegative()
            .isLessThan(changedTableNames.indexOf("parcels"));

        assertThatThrownBy(
            () -> environmentPromotionFacade.promote(
                PROJECT_DEPLOYMENT, projectDeploymentId, SOURCE_ENVIRONMENT_ID, TARGET_ENVIRONMENT_ID, Map.of(),
                preview.destructiveChangesHash()))
                    .isInstanceOf(ConfigurationException.class);

        assertThat(tableExists(ordersId, TARGET_ENVIRONMENT_ID)).isFalse();
        assertThat(targetColumns(parcelsId)).containsExactly(new ColumnSpec("sent", ColumnType.DATE));
        assertThat(countProjectDeployments(TARGET_ENVIRONMENT_ID)).isZero();
    }

    @Test
    void testPromoteCreatesEmptyTableWithSameColumns() {
        long dataTableId = createTable(
            "orders", SOURCE_ENVIRONMENT_ID, new ColumnSpec("title", ColumnType.STRING),
            new ColumnSpec("amount", ColumnType.NUMBER), new ColumnSpec("paid", ColumnType.BOOLEAN));

        workspaceDataTableFacade.insertRow(
            dataTableId, Map.of("title", "first", "amount", 10, "paid", true), SOURCE_ENVIRONMENT_ID);
        workspaceDataTableFacade.insertRow(
            dataTableId, Map.of("title", "second", "amount", 20, "paid", false), SOURCE_ENVIRONMENT_ID);

        EnvironmentPromotionResult environmentPromotionResult = promote(dataTableId);

        assertThat(environmentPromotionResult.targetId()).isEqualTo(dataTableId);
        assertThat(environmentPromotionResult.created()).isTrue();
        assertThat(environmentPromotionResult.unresolvedConnectionIds()).isEmpty();
        assertThat(targetColumns(dataTableId)).containsExactly(
            new ColumnSpec("title", ColumnType.STRING), new ColumnSpec("amount", ColumnType.NUMBER),
            new ColumnSpec("paid", ColumnType.BOOLEAN));
        assertThat(countRows(dataTableId, TARGET_ENVIRONMENT_ID)).isZero();
        assertThat(countRows(dataTableId, SOURCE_ENVIRONMENT_ID)).isEqualTo(2);
        assertThat(permissionService.getResourceScopeChecks())
            .contains(new ResourceScopeCheck(dataTableId, "DataTable", "DATA_TABLE_EDIT"));
    }

    @Test
    void testPromoteFullSyncAddsDropsAndRetypes() {
        long dataTableId = createTable(
            "invoices", SOURCE_ENVIRONMENT_ID, new ColumnSpec("title", ColumnType.STRING),
            new ColumnSpec("quantity", ColumnType.INTEGER), new ColumnSpec("approved", ColumnType.BOOLEAN));

        createTable(
            "invoices", TARGET_ENVIRONMENT_ID, new ColumnSpec("title", ColumnType.STRING),
            new ColumnSpec("quantity", ColumnType.STRING), new ColumnSpec("legacy", ColumnType.DATE));

        workspaceDataTableFacade.insertRow(
            dataTableId, Map.of("title", "kept", "quantity", "5"), TARGET_ENVIRONMENT_ID);

        EnvironmentPromotionResult environmentPromotionResult = promote(dataTableId);

        assertThat(environmentPromotionResult.targetId()).isEqualTo(dataTableId);
        assertThat(environmentPromotionResult.created()).isFalse();
        assertThat(targetColumns(dataTableId)).containsExactlyInAnyOrder(
            new ColumnSpec("title", ColumnType.STRING), new ColumnSpec("quantity", ColumnType.INTEGER),
            new ColumnSpec("approved", ColumnType.BOOLEAN));

        Map<String, Object> row = jdbcTemplate.queryForMap(
            "SELECT title, quantity FROM " + physicalName(dataTableId, TARGET_ENVIRONMENT_ID));

        assertThat(row).containsEntry("title", "kept");
        assertThat(((Number) row.get("quantity")).intValue()).isEqualTo(5);
    }

    @Test
    void testPromoteUpdateKeepsTargetRowsAndCopiesNoSourceRows() {
        long dataTableId = createTable(
            "receipts", SOURCE_ENVIRONMENT_ID, new ColumnSpec("title", ColumnType.STRING),
            new ColumnSpec("total", ColumnType.NUMBER));

        createTable("receipts", TARGET_ENVIRONMENT_ID, new ColumnSpec("title", ColumnType.STRING));

        workspaceDataTableFacade.insertRow(
            dataTableId, Map.of("title", "source-first", "total", 1), SOURCE_ENVIRONMENT_ID);
        workspaceDataTableFacade.insertRow(
            dataTableId, Map.of("title", "source-second", "total", 2), SOURCE_ENVIRONMENT_ID);
        workspaceDataTableFacade.insertRow(dataTableId, Map.of("title", "target-own"), TARGET_ENVIRONMENT_ID);

        EnvironmentPromotionResult environmentPromotionResult = promote(dataTableId);

        assertThat(environmentPromotionResult.created()).isFalse();
        assertThat(countRows(dataTableId, TARGET_ENVIRONMENT_ID)).isEqualTo(1);
        assertThat(selectString("title", dataTableId)).isEqualTo("target-own");
        assertThat(countRows(dataTableId, SOURCE_ENVIRONMENT_ID)).isEqualTo(2);
    }

    @Test
    void testPromoteRefusesUnsupportedColumnTypeChange() {
        long dataTableId = createTable("parcels", SOURCE_ENVIRONMENT_ID, new ColumnSpec("sent", ColumnType.BOOLEAN));

        createTable("parcels", TARGET_ENVIRONMENT_ID, new ColumnSpec("sent", ColumnType.DATE));

        assertThatThrownBy(() -> promote(dataTableId))
            .isInstanceOf(ConfigurationException.class)
            .hasMessageContaining("'sent'")
            .hasMessageContaining("not supported")
            .satisfies(throwable -> assertThat(((ConfigurationException) throwable).getErrorKey())
                .isEqualTo(DataTablePromotionErrorType.SCHEMA_CHANGE_FAILED.getErrorKey()));

        assertThat(targetColumns(dataTableId)).containsExactly(new ColumnSpec("sent", ColumnType.DATE));
    }

    @ParameterizedTest
    @CsvSource({
        "FILE, LINK", "LINK, FILE", "FILE, STRING", "STRING, FILE"
    })
    void testPromoteRefusesAChangeToOrFromAFileColumn(ColumnType targetType, ColumnType sourceType) {
        long customersId = createTable(
            "customers", SOURCE_ENVIRONMENT_ID, new ColumnSpec("name", ColumnType.STRING));

        createTable("customers", TARGET_ENVIRONMENT_ID, new ColumnSpec("name", ColumnType.STRING));

        long dataTableId = createTable(
            "products", SOURCE_ENVIRONMENT_ID, new ColumnSpec("title", ColumnType.STRING),
            photoColumn(sourceType, customersId), new ColumnSpec("added", ColumnType.STRING));

        createTable(
            "products", TARGET_ENVIRONMENT_ID, new ColumnSpec("title", ColumnType.STRING),
            photoColumn(targetType, customersId), new ColumnSpec("legacy", ColumnType.STRING));

        workspaceDataTableFacade.insertRow(
            dataTableId,
            Map.of("title", "Plum", "legacy", "kept", "photo", photoValue(targetType, dataTableId, customersId)),
            TARGET_ENVIRONMENT_ID);

        List<ColumnSpec> targetColumns = targetColumns(dataTableId);
        List<DataTableRow> targetRows = workspaceDataTableFacade.listRows(dataTableId, 10, 0, TARGET_ENVIRONMENT_ID);

        EnvironmentPromotionPreview preview = preview(dataTableId);

        assertThat(preview.changes())
            .filteredOn(change -> "photo".equals(change.name()))
            .extracting(PromotionChange::kind, PromotionChange::detail, PromotionChange::destructive)
            .containsExactly(
                tuple(PromotionChange.Kind.UPDATE, targetType + " → " + sourceType, false));
        assertThat(preview.warnings()).contains(
            "Column 'photo' of data table 'products' cannot be changed from %s to %s; the promotion will fail."
                .formatted(targetType, sourceType));

        assertThatThrownBy(() -> promote(dataTableId))
            .isInstanceOf(ConfigurationException.class)
            .hasMessage(
                "Changing column 'photo' of data table 'products' from %s to %s failed: the conversion is not supported",
                targetType, sourceType);

        assertThat(targetColumns(dataTableId)).isEqualTo(targetColumns);
        assertThat(workspaceDataTableFacade.listRows(dataTableId, 10, 0, TARGET_ENVIRONMENT_ID)).isEqualTo(targetRows);
        assertThat(targetRows)
            .hasSize(1)
            .allSatisfy(dataTableRow -> assertThat(dataTableRow.values()
                .get("photo")).isNotNull());
    }

    @Test
    void testPromoteAddsAFileColumnWithoutFiles() {
        long dataTableId = createTable(
            "products", SOURCE_ENVIRONMENT_ID, new ColumnSpec("title", ColumnType.STRING),
            new ColumnSpec("photo", ColumnType.FILE));

        createTable("products", TARGET_ENVIRONMENT_ID, new ColumnSpec("title", ColumnType.STRING));

        workspaceDataTableFacade.insertRow(
            dataTableId, Map.of("title", "Plum", "photo", fileUpload(dataTableId, SOURCE_ENVIRONMENT_ID)),
            SOURCE_ENVIRONMENT_ID);
        workspaceDataTableFacade.insertRow(dataTableId, Map.of("title", "Fig"), TARGET_ENVIRONMENT_ID);

        promote(dataTableId);

        assertThat(targetColumns(dataTableId)).containsExactly(
            new ColumnSpec("title", ColumnType.STRING), new ColumnSpec("photo", ColumnType.FILE));
        assertThat(countFileIndexes(dataTableId)).isEqualTo(1);
        assertThat(countTargetFiles(dataTableId)).isZero();
        assertThat(selectLong("photo", dataTableId)).isNull();
    }

    @Test
    void testPromoteCreatesATableWithAFileColumn() {
        long dataTableId = createTable(
            "products", SOURCE_ENVIRONMENT_ID, new ColumnSpec("title", ColumnType.STRING),
            new ColumnSpec("photo", ColumnType.FILE));

        workspaceDataTableFacade.insertRow(
            dataTableId, Map.of("title", "Plum", "photo", fileUpload(dataTableId, SOURCE_ENVIRONMENT_ID)),
            SOURCE_ENVIRONMENT_ID);

        promote(dataTableId);

        assertThat(targetColumns(dataTableId)).containsExactly(
            new ColumnSpec("title", ColumnType.STRING), new ColumnSpec("photo", ColumnType.FILE));
        assertThat(countFileIndexes(dataTableId)).isEqualTo(1);
        assertThat(countTargetFiles(dataTableId)).isZero();
        assertThat(countRows(dataTableId, TARGET_ENVIRONMENT_ID)).isZero();
    }

    @Test
    void testPromoteRefusesSourceTableWithoutColumns() {
        long dataTableId = createTable("archive", SOURCE_ENVIRONMENT_ID, new ColumnSpec("name", ColumnType.STRING));

        workspaceDataTableFacade.removeColumn(dataTableId, "name", SOURCE_ENVIRONMENT_ID);

        assertThatThrownBy(() -> promote(dataTableId))
            .isInstanceOf(ConfigurationException.class)
            .hasMessageContaining("has no columns")
            .satisfies(throwable -> assertThat(((ConfigurationException) throwable).getErrorKey())
                .isEqualTo(DataTablePromotionErrorType.SCHEMA_CHANGE_FAILED.getErrorKey()));

        assertThat(tableExists(dataTableId, TARGET_ENVIRONMENT_ID)).isFalse();
    }

    @Test
    void testFailedRetypeRollsBackEverything() {
        long dataTableId = createTable("shipments", SOURCE_ENVIRONMENT_ID, new ColumnSpec("b", ColumnType.INTEGER));

        createTable(
            "shipments", TARGET_ENVIRONMENT_ID, new ColumnSpec("a", ColumnType.STRING),
            new ColumnSpec("b", ColumnType.STRING));

        workspaceDataTableFacade.insertRow(dataTableId, Map.of("a", "kept", "b", "x"), TARGET_ENVIRONMENT_ID);

        assertThatThrownBy(() -> promote(dataTableId))
            .isInstanceOf(ConfigurationException.class)
            .hasMessageContaining("shipments")
            .hasMessageContaining("'b'")
            .hasCauseExactlyInstanceOf(DataIntegrityViolationException.class)
            .satisfies(throwable -> assertThat(((ConfigurationException) throwable).getErrorKey())
                .isEqualTo(DataTablePromotionErrorType.SCHEMA_CHANGE_FAILED.getErrorKey()));

        assertThat(targetColumns(dataTableId)).containsExactly(
            new ColumnSpec("a", ColumnType.STRING), new ColumnSpec("b", ColumnType.STRING));

        Map<String, Object> row = jdbcTemplate.queryForMap(
            "SELECT a, b FROM " + physicalName(dataTableId, TARGET_ENVIRONMENT_ID));

        assertThat(row)
            .containsEntry("a", "kept")
            .containsEntry("b", "x");
    }

    @Test
    void testPromotesLinkedTablesAndCycles() {
        long firstDataTableId =
            createTable("authors", SOURCE_ENVIRONMENT_ID, new ColumnSpec("name", ColumnType.STRING));
        long secondDataTableId = createTable(
            "books", SOURCE_ENVIRONMENT_ID, new ColumnSpec("title", ColumnType.STRING),
            linkColumn("author", firstDataTableId, LinkDeleteRule.CLEAR, "name"));

        workspaceDataTableFacade.addColumn(
            firstDataTableId, linkColumn("favorite_book", secondDataTableId, LinkDeleteRule.BLOCK, "title"),
            SOURCE_ENVIRONMENT_ID);

        EnvironmentPromotionResult environmentPromotionResult = promote(firstDataTableId);

        assertThat(environmentPromotionResult.targetId()).isEqualTo(firstDataTableId);
        assertThat(environmentPromotionResult.created()).isTrue();
        assertThat(targetColumns(firstDataTableId)).containsExactly(
            new ColumnSpec("name", ColumnType.STRING),
            linkColumn("favorite_book", secondDataTableId, LinkDeleteRule.BLOCK, "title"));
        assertThat(targetColumns(secondDataTableId)).containsExactly(
            new ColumnSpec("title", ColumnType.STRING),
            linkColumn("author", firstDataTableId, LinkDeleteRule.CLEAR, "name"));
    }

    @Test
    void testPromoteCreatesPulledInLinkedTablesEmpty() {
        long authorDataTableId =
            createTable("writers", SOURCE_ENVIRONMENT_ID, new ColumnSpec("name", ColumnType.STRING));
        long bookDataTableId = createTable(
            "novels", SOURCE_ENVIRONMENT_ID, new ColumnSpec("title", ColumnType.STRING),
            linkColumn("writer", authorDataTableId, LinkDeleteRule.CLEAR, "name"));

        DataTableRow authorRow = workspaceDataTableFacade.insertRow(
            authorDataTableId, Map.of("name", "ada"), SOURCE_ENVIRONMENT_ID);

        workspaceDataTableFacade.insertRow(
            bookDataTableId, Map.of("title", "notes", "writer", authorRow.id()), SOURCE_ENVIRONMENT_ID);

        promote(bookDataTableId);

        assertThat(countRows(bookDataTableId, TARGET_ENVIRONMENT_ID)).isZero();
        assertThat(countRows(authorDataTableId, TARGET_ENVIRONMENT_ID)).isZero();
        assertThat(countRows(bookDataTableId, SOURCE_ENVIRONMENT_ID)).isEqualTo(1);
        assertThat(countRows(authorDataTableId, SOURCE_ENVIRONMENT_ID)).isEqualTo(1);
    }

    @Test
    void testPromoteCreatesALinkOnlyTableWhoseDisplayColumnIsNewToTheExistingLinkedTable() {
        long reviewerDataTableId =
            createTable("reviewers", SOURCE_ENVIRONMENT_ID, new ColumnSpec("name", ColumnType.STRING));

        promote(reviewerDataTableId);

        workspaceDataTableFacade.addColumn(
            reviewerDataTableId, new ColumnSpec("email", ColumnType.STRING), SOURCE_ENVIRONMENT_ID);

        long reviewDataTableId = createTable(
            "reviews", SOURCE_ENVIRONMENT_ID,
            linkColumn("reviewer", reviewerDataTableId, LinkDeleteRule.CLEAR, "email"));

        EnvironmentPromotionResult environmentPromotionResult = promote(reviewDataTableId);

        assertThat(environmentPromotionResult.created()).isTrue();
        assertThat(targetColumns(reviewerDataTableId)).containsExactly(
            new ColumnSpec("name", ColumnType.STRING), new ColumnSpec("email", ColumnType.STRING));
        assertThat(targetColumns(reviewDataTableId))
            .containsExactly(linkColumn("reviewer", reviewerDataTableId, LinkDeleteRule.CLEAR, "email"));
    }

    @Test
    void testPromoteCreatesALinkOnlyTableAfterTheTableItLinksTo() {
        long reviewerDataTableId =
            createTable("reviewers", SOURCE_ENVIRONMENT_ID, new ColumnSpec("name", ColumnType.STRING));
        long reviewDataTableId = createTable(
            "reviews", SOURCE_ENVIRONMENT_ID, linkColumn("reviewer", reviewerDataTableId, LinkDeleteRule.CLEAR, null));

        EnvironmentPromotionResult environmentPromotionResult = promote(reviewDataTableId);

        assertThat(environmentPromotionResult.created()).isTrue();
        assertThat(tableExists(reviewerDataTableId, TARGET_ENVIRONMENT_ID)).isTrue();
        assertThat(tableExists(reviewDataTableId, TARGET_ENVIRONMENT_ID)).isTrue();
        assertThat(targetColumns(reviewDataTableId))
            .containsExactly(linkColumn("reviewer", reviewerDataTableId, LinkDeleteRule.CLEAR, null));
    }

    @Test
    void testSyncsExistingLinkedTableMissingDisplayColumn() {
        long customerDataTableId = createTable(
            "customers", SOURCE_ENVIRONMENT_ID, new ColumnSpec("name", ColumnType.STRING),
            new ColumnSpec("code", ColumnType.STRING));
        long orderDataTableId = createTable(
            "purchases", SOURCE_ENVIRONMENT_ID, new ColumnSpec("title", ColumnType.STRING),
            linkColumn("customer", customerDataTableId, LinkDeleteRule.BLOCK, "code"));

        createTable("customers", TARGET_ENVIRONMENT_ID, new ColumnSpec("name", ColumnType.STRING));

        EnvironmentPromotionResult environmentPromotionResult = promote(orderDataTableId);

        assertThat(environmentPromotionResult.created()).isTrue();
        assertThat(targetColumns(customerDataTableId)).containsExactly(
            new ColumnSpec("name", ColumnType.STRING), new ColumnSpec("code", ColumnType.STRING));
        assertThat(targetColumns(orderDataTableId)).containsExactly(
            new ColumnSpec("title", ColumnType.STRING),
            linkColumn("customer", customerDataTableId, LinkDeleteRule.BLOCK, "code"));
    }

    @Test
    void testPromoteDeleteRuleChangeKeepsLinkValues() {
        long customerDataTableId = createTable(
            "patrons", SOURCE_ENVIRONMENT_ID, new ColumnSpec("name", ColumnType.STRING));
        long orderDataTableId = createTable(
            "loans", SOURCE_ENVIRONMENT_ID, new ColumnSpec("title", ColumnType.STRING),
            linkColumn("patron", customerDataTableId, LinkDeleteRule.CLEAR, "name"));

        createTable("patrons", TARGET_ENVIRONMENT_ID, new ColumnSpec("name", ColumnType.STRING));
        createTable(
            "loans", TARGET_ENVIRONMENT_ID, new ColumnSpec("title", ColumnType.STRING),
            linkColumn("patron", customerDataTableId, LinkDeleteRule.BLOCK, null));

        DataTableRow customerRow = workspaceDataTableFacade.insertRow(
            customerDataTableId, Map.of("name", "ada"), TARGET_ENVIRONMENT_ID);

        workspaceDataTableFacade.insertRow(
            orderDataTableId, Map.of("title", "loan", "patron", customerRow.id()), TARGET_ENVIRONMENT_ID);

        EnvironmentPromotionPreview environmentPromotionPreview = preview(orderDataTableId);

        assertThat(environmentPromotionPreview.changes())
            .filteredOn(PromotionChange::assetType, "COLUMN")
            .extracting(
                PromotionChange::kind, PromotionChange::parentName, PromotionChange::name, PromotionChange::detail,
                PromotionChange::destructive)
            .containsExactly(tuple(PromotionChange.Kind.UPDATE, "loans", "patron", null, false));
        assertThat(environmentPromotionPreview.warnings()).noneSatisfy(
            warning -> assertThat(warning).contains("patron"));

        promote(orderDataTableId);

        assertThat(targetColumns(orderDataTableId)).containsExactly(
            new ColumnSpec("title", ColumnType.STRING),
            linkColumn("patron", customerDataTableId, LinkDeleteRule.CLEAR, "name"));
        assertThat(selectLong("patron", orderDataTableId)).isEqualTo(customerRow.id());
    }

    @Test
    void testPromoteLinkTargetChangeClearsLinkValues() {
        long firstDataTableId =
            createTable("shelves", SOURCE_ENVIRONMENT_ID, new ColumnSpec("name", ColumnType.STRING));
        long secondDataTableId = createTable("rooms", SOURCE_ENVIRONMENT_ID, new ColumnSpec("name", ColumnType.STRING));
        long itemDataTableId = createTable(
            "items", SOURCE_ENVIRONMENT_ID, new ColumnSpec("title", ColumnType.STRING),
            linkColumn("place", secondDataTableId, LinkDeleteRule.BLOCK, null));

        createTable("shelves", TARGET_ENVIRONMENT_ID, new ColumnSpec("name", ColumnType.STRING));
        createTable("rooms", TARGET_ENVIRONMENT_ID, new ColumnSpec("name", ColumnType.STRING));
        createTable(
            "items", TARGET_ENVIRONMENT_ID, new ColumnSpec("title", ColumnType.STRING),
            linkColumn("place", firstDataTableId, LinkDeleteRule.BLOCK, null));

        DataTableRow shelfRow = workspaceDataTableFacade.insertRow(
            firstDataTableId, Map.of("name", "top"), TARGET_ENVIRONMENT_ID);

        workspaceDataTableFacade.insertRow(
            itemDataTableId, Map.of("title", "book", "place", shelfRow.id()), TARGET_ENVIRONMENT_ID);

        EnvironmentPromotionPreview environmentPromotionPreview = preview(itemDataTableId);

        assertThat(environmentPromotionPreview.warnings()).anySatisfy(
            warning -> assertThat(warning).contains("'place'", "'items'", "cleared"));

        promote(itemDataTableId);

        assertThat(targetColumns(itemDataTableId)).containsExactly(
            new ColumnSpec("title", ColumnType.STRING),
            linkColumn("place", secondDataTableId, LinkDeleteRule.BLOCK, null));
        assertThat(selectLong("place", itemDataTableId)).isNull();
        assertThat(selectString("title", itemDataTableId)).isEqualTo("book");
    }

    @Test
    void testPromoteSwapsScalarAndLinkColumns() {
        long customerDataTableId = createTable(
            "members", SOURCE_ENVIRONMENT_ID, new ColumnSpec("name", ColumnType.STRING));
        long orderDataTableId = createTable(
            "bookings", SOURCE_ENVIRONMENT_ID, new ColumnSpec("title", ColumnType.STRING),
            linkColumn("member", customerDataTableId, LinkDeleteRule.BLOCK, "name"),
            new ColumnSpec("referrer", ColumnType.STRING));

        createTable("members", TARGET_ENVIRONMENT_ID, new ColumnSpec("name", ColumnType.STRING));
        createTable(
            "bookings", TARGET_ENVIRONMENT_ID, new ColumnSpec("title", ColumnType.STRING),
            new ColumnSpec("member", ColumnType.INTEGER),
            linkColumn("referrer", customerDataTableId, LinkDeleteRule.CLEAR, null));

        EnvironmentPromotionResult environmentPromotionResult = promote(orderDataTableId);

        assertThat(environmentPromotionResult.created()).isFalse();
        assertThat(targetColumns(orderDataTableId)).containsExactlyInAnyOrder(
            new ColumnSpec("title", ColumnType.STRING),
            linkColumn("member", customerDataTableId, LinkDeleteRule.BLOCK, "name"),
            new ColumnSpec("referrer", ColumnType.STRING));
    }

    @Test
    void testPreviewListsChangesPerTablePromotedTableFirst() {
        long customerDataTableId = createTable(
            "clients", SOURCE_ENVIRONMENT_ID, new ColumnSpec("name", ColumnType.STRING));
        long orderDataTableId = createTable(
            "tickets", SOURCE_ENVIRONMENT_ID, new ColumnSpec("title", ColumnType.STRING),
            linkColumn("client", customerDataTableId, LinkDeleteRule.BLOCK, "name"));

        EnvironmentPromotionPreview environmentPromotionPreview = preview(orderDataTableId);

        assertThat(environmentPromotionPreview.resourceType()).isEqualTo(DataTablePromotionContributor.RESOURCE_TYPE);
        assertThat(environmentPromotionPreview.existingTargetId()).isNull();
        assertThat(environmentPromotionPreview.connections()).isEmpty();
        assertThat(environmentPromotionPreview.changes())
            .extracting(
                PromotionChange::kind, PromotionChange::assetType, PromotionChange::parentName, PromotionChange::name,
                PromotionChange::detail)
            .containsExactly(
                tuple(PromotionChange.Kind.CREATE, "DATA_TABLE", null, "tickets", null),
                tuple(PromotionChange.Kind.CREATE, "COLUMN", "tickets", "title", "STRING"),
                tuple(PromotionChange.Kind.CREATE, "COLUMN", "tickets", "client", "LINK"),
                tuple(PromotionChange.Kind.CREATE, "DATA_TABLE", null, "clients", null),
                tuple(PromotionChange.Kind.CREATE, "COLUMN", "clients", "name", "STRING"));
        assertThat(environmentPromotionPreview.warnings()).contains(
            "The data table is created empty in Staging; rows are not promoted.",
            "Linked data table 'clients' does not exist in Staging and will be created empty.");
    }

    @Test
    void testPreviewReportsExistingTarget() {
        long dataTableId = createTable("notes", SOURCE_ENVIRONMENT_ID, new ColumnSpec("body", ColumnType.STRING));

        createTable("notes", TARGET_ENVIRONMENT_ID, new ColumnSpec("body", ColumnType.INTEGER));

        EnvironmentPromotionPreview environmentPromotionPreview = preview(dataTableId);

        assertThat(environmentPromotionPreview.existingTargetId()).isEqualTo(dataTableId);
        assertThat(environmentPromotionPreview.existingTargetName()).isEqualTo("notes");
        assertThat(environmentPromotionPreview.changes())
            .filteredOn(PromotionChange::assetType, "COLUMN")
            .extracting(
                PromotionChange::kind, PromotionChange::parentName, PromotionChange::name, PromotionChange::detail,
                PromotionChange::destructive)
            .containsExactly(tuple(PromotionChange.Kind.UPDATE, "notes", "body", "INTEGER → STRING", false));
    }

    @Test
    void testPreviewWarnsAboutLossyColumnTypeChange() {
        long dataTableId = createTable("prices", SOURCE_ENVIRONMENT_ID, new ColumnSpec("amount", ColumnType.INTEGER));

        createTable("prices", TARGET_ENVIRONMENT_ID, new ColumnSpec("amount", ColumnType.NUMBER));

        EnvironmentPromotionPreview environmentPromotionPreview = preview(dataTableId);

        assertThat(environmentPromotionPreview.warnings()).anySatisfy(
            warning -> assertThat(warning).contains("'amount'", "'prices'", "NUMBER", "INTEGER", "truncate"));
    }

    @Test
    void testPreviewWarnsAboutUnsupportedColumnTypeChange() {
        long dataTableId = createTable("events", SOURCE_ENVIRONMENT_ID, new ColumnSpec("held", ColumnType.BOOLEAN));

        createTable("events", TARGET_ENVIRONMENT_ID, new ColumnSpec("held", ColumnType.DATE));

        EnvironmentPromotionPreview environmentPromotionPreview = preview(dataTableId);

        assertThat(environmentPromotionPreview.warnings()).anySatisfy(
            warning -> assertThat(warning).contains("'held'", "'events'", "DATE", "BOOLEAN", "will fail"));
    }

    @Test
    void testPreviewDoesNotWarnAboutLosslessColumnTypeChange() {
        long dataTableId = createTable("memos", SOURCE_ENVIRONMENT_ID, new ColumnSpec("body", ColumnType.STRING));

        createTable("memos", TARGET_ENVIRONMENT_ID, new ColumnSpec("body", ColumnType.INTEGER));

        EnvironmentPromotionPreview environmentPromotionPreview = preview(dataTableId);

        assertThat(environmentPromotionPreview.warnings()).noneSatisfy(
            warning -> assertThat(warning).contains("'body'"));
    }

    @Test
    void testRefusesSameSourceAndTargetEnvironment() {
        long dataTableId = createTable("labels", SOURCE_ENVIRONMENT_ID, new ColumnSpec("name", ColumnType.STRING));

        assertThatThrownBy(
            () -> dataTablePromotionContributor.preview(dataTableId, Environment.DEVELOPMENT, Environment.DEVELOPMENT))
                .isInstanceOf(ConfigurationException.class)
                .satisfies(throwable -> assertThat(((ConfigurationException) throwable).getErrorKey())
                    .isEqualTo(EnvironmentPromotionErrorType.SAME_ENVIRONMENT.getErrorKey()));

        assertThatThrownBy(
            () -> dataTablePromotionContributor.promote(
                dataTableId, Environment.DEVELOPMENT, Environment.DEVELOPMENT, Map.of(), null))
                    .isInstanceOf(ConfigurationException.class)
                    .satisfies(throwable -> assertThat(((ConfigurationException) throwable).getErrorKey())
                        .isEqualTo(EnvironmentPromotionErrorType.SAME_ENVIRONMENT.getErrorKey()));
    }

    @Test
    void testRefusesSourceMissingInSourceEnvironment() {
        long dataTableId = createTable("drafts", TARGET_ENVIRONMENT_ID, new ColumnSpec("name", ColumnType.STRING));

        assertThatThrownBy(() -> preview(dataTableId))
            .isInstanceOf(ConfigurationException.class)
            .satisfies(throwable -> assertThat(((ConfigurationException) throwable).getErrorKey())
                .isEqualTo(EnvironmentPromotionErrorType.SOURCE_NOT_FOUND.getErrorKey()));
    }

    @Test
    void testRefusesConnectionMappings() {
        long dataTableId = createTable("tasks", SOURCE_ENVIRONMENT_ID, new ColumnSpec("name", ColumnType.STRING));

        assertThatThrownBy(
            () -> dataTablePromotionContributor.promote(
                dataTableId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(1L, 2L), null))
                    .isInstanceOf(ConfigurationException.class)
                    .satisfies(throwable -> assertThat(((ConfigurationException) throwable).getErrorKey())
                        .isEqualTo(EnvironmentPromotionErrorType.TARGET_CONNECTION_INVALID.getErrorKey()));

        assertThat(tableExists(dataTableId, TARGET_ENVIRONMENT_ID)).isFalse();
    }

    @Test
    void testPreviewChangesNothing() {
        long customerDataTableId = createTable(
            "vendors", SOURCE_ENVIRONMENT_ID, new ColumnSpec("name", ColumnType.STRING),
            new ColumnSpec("code", ColumnType.STRING));
        long orderDataTableId = createTable(
            "deliveries", SOURCE_ENVIRONMENT_ID, new ColumnSpec("title", ColumnType.INTEGER),
            linkColumn("vendor", customerDataTableId, LinkDeleteRule.BLOCK, "code"));

        createTable("deliveries", TARGET_ENVIRONMENT_ID, new ColumnSpec("title", ColumnType.STRING),
            new ColumnSpec("legacy", ColumnType.DATE));

        EnvironmentPromotionPreview environmentPromotionPreview = preview(orderDataTableId);

        assertThat(environmentPromotionPreview.changes()).isNotEmpty();
        assertThat(targetColumns(orderDataTableId)).containsExactly(
            new ColumnSpec("title", ColumnType.STRING), new ColumnSpec("legacy", ColumnType.DATE));
        assertThat(tableExists(customerDataTableId, TARGET_ENVIRONMENT_ID)).isFalse();
    }

    @Test
    void testPreviewAndPromoteRequireDataTableEditPermission() {
        assertPreAuthorize(
            DataTablePromotionContributor.class, "preview",
            new Class<?>[] {
                long.class, Environment.class, Environment.class
            },
            PERMISSION_EXPRESSION);
        assertPreAuthorize(
            DataTablePromotionContributor.class, "promote",
            new Class<?>[] {
                long.class, Environment.class, Environment.class, Map.class, String.class
            },
            PERMISSION_EXPRESSION);
    }

    @Test
    void testDropColumnChangesHash() {
        long dataTableId = createTable("ledgers", SOURCE_ENVIRONMENT_ID, new ColumnSpec("title", ColumnType.STRING));

        createTable("ledgers", TARGET_ENVIRONMENT_ID, new ColumnSpec("title", ColumnType.STRING));

        EnvironmentPromotionPreview withoutDrop = preview(dataTableId);

        assertThat(withoutDrop.destructiveChangesHash())
            .isEqualTo(PromotionChangeHashes.destructiveChangesHash(List.of()));

        workspaceDataTableFacade.addColumn(
            dataTableId, new ColumnSpec("legacy", ColumnType.DATE), TARGET_ENVIRONMENT_ID);

        EnvironmentPromotionPreview withDrop = preview(dataTableId);

        PromotionChange droppedColumn = new PromotionChange(
            PromotionChange.Kind.DELETE, "COLUMN", "legacy", "ledgers", "legacy", null, true);

        assertThat(withDrop.destructiveChangesHash())
            .isEqualTo(PromotionChangeHashes.destructiveChangesHash(List.of(droppedColumn)))
            .isNotEqualTo(withoutDrop.destructiveChangesHash());
        assertThat(withDrop.changes()).containsExactly(
            new PromotionChange(PromotionChange.Kind.UPDATE, "DATA_TABLE", "ledgers", null, "ledgers", null, false),
            new PromotionChange(PromotionChange.Kind.DELETE, "COLUMN", "legacy", "ledgers", "legacy", "DATE", true));
    }

    @Test
    void testLinkRetargetIsDestructive() {
        long firstDataTableId =
            createTable("racks", SOURCE_ENVIRONMENT_ID, new ColumnSpec("name", ColumnType.STRING));
        long secondDataTableId = createTable("bins", SOURCE_ENVIRONMENT_ID, new ColumnSpec("name", ColumnType.STRING));
        long itemDataTableId = createTable(
            "parts", SOURCE_ENVIRONMENT_ID, new ColumnSpec("title", ColumnType.STRING),
            linkColumn("place", secondDataTableId, LinkDeleteRule.BLOCK, null));

        createTable("racks", TARGET_ENVIRONMENT_ID, new ColumnSpec("name", ColumnType.STRING));
        createTable("bins", TARGET_ENVIRONMENT_ID, new ColumnSpec("name", ColumnType.STRING));
        createTable(
            "parts", TARGET_ENVIRONMENT_ID, new ColumnSpec("title", ColumnType.STRING),
            linkColumn("place", firstDataTableId, LinkDeleteRule.BLOCK, null));

        EnvironmentPromotionPreview environmentPromotionPreview = preview(itemDataTableId);

        PromotionChange retargetedColumn = new PromotionChange(
            PromotionChange.Kind.UPDATE, "COLUMN", "place:" + firstDataTableId + ">" + secondDataTableId, "parts",
            "place", null, true);

        assertThat(environmentPromotionPreview.destructiveChangesHash())
            .isEqualTo(PromotionChangeHashes.destructiveChangesHash(List.of(retargetedColumn)));
        assertThat(environmentPromotionPreview.changes())
            .filteredOn(PromotionChange::assetType, "COLUMN")
            .extracting(
                PromotionChange::kind, PromotionChange::parentName, PromotionChange::name, PromotionChange::detail,
                PromotionChange::destructive)
            .containsExactly(tuple(PromotionChange.Kind.UPDATE, "parts", "place", "racks → bins", true));
    }

    @Test
    void testLosslessTypeChangeIsNotDestructive() {
        long dataTableId = createTable("quotes", SOURCE_ENVIRONMENT_ID, new ColumnSpec("body", ColumnType.STRING));

        createTable("quotes", TARGET_ENVIRONMENT_ID, new ColumnSpec("body", ColumnType.INTEGER));

        EnvironmentPromotionPreview environmentPromotionPreview = preview(dataTableId);

        assertThat(environmentPromotionPreview.destructiveChangesHash())
            .isEqualTo(PromotionChangeHashes.destructiveChangesHash(List.of()));
        assertThat(environmentPromotionPreview.changes())
            .filteredOn(PromotionChange::assetType, "COLUMN")
            .extracting(
                PromotionChange::kind, PromotionChange::parentName, PromotionChange::name, PromotionChange::detail,
                PromotionChange::destructive)
            .containsExactly(tuple(PromotionChange.Kind.UPDATE, "quotes", "body", "INTEGER → STRING", false));
    }

    @Test
    void testLossyTypeChangeIsDestructive() {
        long dataTableId = createTable("rates", SOURCE_ENVIRONMENT_ID, new ColumnSpec("amount", ColumnType.INTEGER));

        createTable("rates", TARGET_ENVIRONMENT_ID, new ColumnSpec("amount", ColumnType.NUMBER));

        EnvironmentPromotionPreview environmentPromotionPreview = preview(dataTableId);

        PromotionChange truncatedColumn = new PromotionChange(
            PromotionChange.Kind.UPDATE, "COLUMN", "amount:NUMBER>INTEGER", "rates", "amount", null, true);

        assertThat(environmentPromotionPreview.destructiveChangesHash())
            .isEqualTo(PromotionChangeHashes.destructiveChangesHash(List.of(truncatedColumn)));
        assertThat(environmentPromotionPreview.changes())
            .filteredOn(PromotionChange::assetType, "COLUMN")
            .extracting(
                PromotionChange::kind, PromotionChange::parentName, PromotionChange::name, PromotionChange::detail,
                PromotionChange::destructive)
            .containsExactly(tuple(PromotionChange.Kind.UPDATE, "rates", "amount", "NUMBER → INTEGER", true));
    }

    @Test
    void testLinkedTableCreateIsListed() {
        long customerDataTableId = createTable(
            "buyers", SOURCE_ENVIRONMENT_ID, new ColumnSpec("name", ColumnType.STRING));
        long orderDataTableId = createTable(
            "baskets", SOURCE_ENVIRONMENT_ID, new ColumnSpec("title", ColumnType.STRING),
            linkColumn("buyer", customerDataTableId, LinkDeleteRule.BLOCK, "name"));

        EnvironmentPromotionPreview environmentPromotionPreview = preview(orderDataTableId);

        assertThat(environmentPromotionPreview.changes())
            .filteredOn(PromotionChange::assetType, "DATA_TABLE")
            .containsExactly(
                new PromotionChange(PromotionChange.Kind.CREATE, "DATA_TABLE", "baskets", null, "baskets", null, false),
                new PromotionChange(PromotionChange.Kind.CREATE, "DATA_TABLE", "buyers", null, "buyers", null, false));
    }

    @Test
    void testPromoteWithStaleHashWritesNothing() {
        long dataTableId = createTable("stock", SOURCE_ENVIRONMENT_ID, new ColumnSpec("title", ColumnType.INTEGER));

        createTable("stock", TARGET_ENVIRONMENT_ID, new ColumnSpec("title", ColumnType.STRING));

        EnvironmentPromotionPreview environmentPromotionPreview = preview(dataTableId);

        String previewedHash = environmentPromotionPreview.destructiveChangesHash();

        workspaceDataTableFacade.addColumn(
            dataTableId, new ColumnSpec("legacy", ColumnType.DATE), TARGET_ENVIRONMENT_ID);

        assertThatThrownBy(
            () -> dataTablePromotionContributor.promote(
                dataTableId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), previewedHash))
                    .isInstanceOf(ConfigurationException.class)
                    .satisfies(throwable -> assertThat(((ConfigurationException) throwable).getErrorKey())
                        .isEqualTo(EnvironmentPromotionErrorType.PROMOTION_PREVIEW_STALE.getErrorKey()));

        assertThat(targetColumns(dataTableId)).containsExactly(
            new ColumnSpec("title", ColumnType.STRING), new ColumnSpec("legacy", ColumnType.DATE));
    }

    @Test
    void testPromoteWithStaleHashAfterTheTargetColumnTypeChangedWritesNothing() {
        long dataTableId = createTable("prices", SOURCE_ENVIRONMENT_ID, new ColumnSpec("amount", ColumnType.INTEGER));

        createTable("prices", TARGET_ENVIRONMENT_ID, new ColumnSpec("amount", ColumnType.NUMBER));

        EnvironmentPromotionPreview environmentPromotionPreview = preview(dataTableId);

        String previewedHash = environmentPromotionPreview.destructiveChangesHash();

        workspaceDataTableFacade.changeColumnType(dataTableId, "amount", ColumnType.STRING, TARGET_ENVIRONMENT_ID);

        assertThatThrownBy(
            () -> dataTablePromotionContributor.promote(
                dataTableId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), previewedHash))
                    .isInstanceOf(ConfigurationException.class)
                    .satisfies(throwable -> assertThat(((ConfigurationException) throwable).getErrorKey())
                        .isEqualTo(EnvironmentPromotionErrorType.PROMOTION_PREVIEW_STALE.getErrorKey()));

        assertThat(targetColumns(dataTableId)).containsExactly(new ColumnSpec("amount", ColumnType.STRING));
    }

    @Test
    void testPromoteWithCurrentHashSucceeds() {
        long dataTableId = createTable("slots", SOURCE_ENVIRONMENT_ID, new ColumnSpec("title", ColumnType.STRING));

        createTable(
            "slots", TARGET_ENVIRONMENT_ID, new ColumnSpec("title", ColumnType.STRING),
            new ColumnSpec("legacy", ColumnType.DATE));

        EnvironmentPromotionPreview environmentPromotionPreview = preview(dataTableId);

        String previewedHash = environmentPromotionPreview.destructiveChangesHash();

        dataTablePromotionContributor.promote(
            dataTableId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), previewedHash);

        assertThat(targetColumns(dataTableId)).containsExactly(new ColumnSpec("title", ColumnType.STRING));
    }

    private int countProjectDeployments(long environmentId) {
        Integer count = jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM project_deployment pd JOIN project p ON p.id = pd.project_id " +
                "WHERE p.workspace_id = ? AND pd.environment = ?",
            Integer.class, WORKSPACE_ID, environmentId);

        return Objects.requireNonNull(count);
    }

    private int countFileIndexes(long dataTableId) {
        Integer count = jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM pg_indexes WHERE schemaname = current_schema() AND tablename = ? AND " +
                "indexname LIKE 'uk_dt_file_%'",
            Integer.class, physicalName(dataTableId, TARGET_ENVIRONMENT_ID));

        return Objects.requireNonNull(count);
    }

    private int countTargetFiles(long dataTableId) {
        Integer count = jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM data_table_file WHERE data_table_id = ? AND environment_id = ?", Integer.class,
            dataTableId, TARGET_ENVIRONMENT_ID);

        return Objects.requireNonNull(count);
    }

    private long createDataTableProjectDeployment(String... tableNames) {
        when(principalJobService.getJobIds(any(), any(), any(), any(), any(), any(), anyBoolean(), anyInt()))
            .thenReturn(Page.empty());

        Project project = projectService.create(
            Project.builder()
                .description("data table project")
                .name("Data Table Project")
                .workspaceId(WORKSPACE_ID)
                .build());

        long projectId = Objects.requireNonNull(project.getId(), "id");

        List<String> tasks = new ArrayList<>();

        for (int index = 0; index < tableNames.length; index++) {
            tasks.add(
                ("{\"name\": \"findRecords_%s\", \"type\": \"dataTable/v1/findRecords\", " +
                    "\"parameters\": {\"table\": \"%s\"}}").formatted(index + 1, tableNames[index]));
        }

        ProjectWorkflow projectWorkflow = projectWorkflowFacade.addWorkflow(
            projectId,
            ("{\"label\": \"Data Table Workflow\", \"description\": \"Data Table Workflow\", \"inputs\": [], " +
                "\"triggers\": [{\"name\": \"trigger_1\", \"type\": \"workflow/v1/newWorkflowCall\"}], " +
                "\"tasks\": [%s]}").formatted(String.join(", ", tasks)));

        projectFacade.publishProject(projectId, "v1", false);

        ProjectDeployment projectDeployment = new ProjectDeployment();

        projectDeployment.setEnvironment(Environment.DEVELOPMENT);
        projectDeployment.setName("data-table-deployment");
        projectDeployment.setProjectId(projectId);
        projectDeployment.setProjectVersion(1);

        ProjectDeploymentWorkflow projectDeploymentWorkflow = new ProjectDeploymentWorkflow();

        projectDeploymentWorkflow.setConnections(List.of());
        projectDeploymentWorkflow.setEnabled(false);
        projectDeploymentWorkflow.setInputs(Map.of());
        projectDeploymentWorkflow.setWorkflowId(projectWorkflow.getWorkflowId());

        return projectDeploymentFacade.createProjectDeployment(
            projectDeployment, List.of(projectDeploymentWorkflow), List.of());
    }

    private void deleteTestProjects() {
        jdbcTemplate.execute("TRUNCATE TABLE project, project_deployment, project_workflow, workflow CASCADE");
    }

    private int countRows(long dataTableId, long environmentId) {
        Integer count = jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM " + physicalName(dataTableId, environmentId), Integer.class);

        return Objects.requireNonNull(count);
    }

    private long createTable(String name, long environmentId, ColumnSpec... columnSpecs) {
        return workspaceDataTableFacade.createTable(name, name, List.of(columnSpecs), WORKSPACE_ID, environmentId);
    }

    private void deleteTestTables() {
        List<Long> dataTableIds = jdbcTemplate.queryForList(
            "SELECT id FROM data_table WHERE workspace_id = ?", Long.class, WORKSPACE_ID);

        for (long dataTableId : dataTableIds) {
            for (Environment environment : Environment.values()) {
                jdbcTemplate.execute(
                    "DROP TABLE IF EXISTS " + physicalName(dataTableId, environment.ordinal()) + " CASCADE");
            }

            jdbcTemplate.update("DELETE FROM data_table_link_column WHERE data_table_id = ?", dataTableId);
            jdbcTemplate.update("DELETE FROM data_table_link_column WHERE target_data_table_id = ?", dataTableId);
        }

        jdbcTemplate.update("DELETE FROM data_table WHERE workspace_id = ?", WORKSPACE_ID);
    }

    private DataTableFileUpload fileUpload(long dataTableId, long environmentId) {
        when(dataTableFileStorage.storeFile(anyString(), any())).thenReturn(new FileEntry("photo.jpg", "url"));

        DataTableStoredUpload dataTableStoredUpload = dataTableFileFacade.storeUpload(
            new NewDataTableFile(dataTableId, environmentId, "photo", "photo.jpg", "image/jpeg", true, 7, 9),
            new byte[] {
                1
            });

        return new DataTableFileUpload(dataTableStoredUpload.uploadId(), 7, 9);
    }

    private static ColumnSpec linkColumn(
        String name, long targetDataTableId, LinkDeleteRule onDelete, String displayColumnName) {

        return new ColumnSpec(name, ColumnType.LINK, new LinkSpec(targetDataTableId, onDelete, displayColumnName));
    }

    private static ColumnSpec photoColumn(ColumnType columnType, long customersId) {
        return columnType == ColumnType.LINK
            ? linkColumn("photo", customersId, LinkDeleteRule.BLOCK, "name") : new ColumnSpec("photo", columnType);
    }

    private Object photoValue(ColumnType columnType, long dataTableId, long customersId) {
        return switch (columnType) {
            case FILE -> fileUpload(dataTableId, TARGET_ENVIRONMENT_ID);
            case LINK -> {
                DataTableRow customerRow = workspaceDataTableFacade.insertRow(
                    customersId, Map.of("name", "Acme"), TARGET_ENVIRONMENT_ID);

                yield customerRow.id();
            }
            default -> "photo.jpg";
        };
    }

    private static String physicalName(long dataTableId, long environmentId) {
        return "dt_" + environmentId + "_" + dataTableId;
    }

    private EnvironmentPromotionPreview preview(long dataTableId) {
        return dataTablePromotionContributor.preview(dataTableId, Environment.DEVELOPMENT, Environment.STAGING);
    }

    private EnvironmentPromotionResult promote(long dataTableId) {
        return dataTablePromotionContributor.promote(
            dataTableId, Environment.DEVELOPMENT, Environment.STAGING, Map.of(), null);
    }

    private boolean tableExists(long dataTableId, long environmentId) {
        Integer count = jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = current_schema() AND " +
                "table_name = ?",
            Integer.class, physicalName(dataTableId, environmentId));

        return Objects.requireNonNull(count) > 0;
    }

    private @Nullable Long selectLong(String columnName, long dataTableId) {
        return jdbcTemplate.queryForObject(
            "SELECT " + columnName + " FROM " + physicalName(dataTableId, TARGET_ENVIRONMENT_ID), Long.class);
    }

    private @Nullable String selectString(String columnName, long dataTableId) {
        return jdbcTemplate.queryForObject(
            "SELECT " + columnName + " FROM " + physicalName(dataTableId, TARGET_ENVIRONMENT_ID), String.class);
    }

    private List<ColumnSpec> targetColumns(long dataTableId) {
        DataTableInfo dataTableInfo = workspaceDataTableFacade.getTable(dataTableId, TARGET_ENVIRONMENT_ID);

        return dataTableInfo.columns();
    }
}
