/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.data.table.promotion.contributor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import com.bytechef.ee.automation.data.table.promotion.contributor.DataTableSchemaChange.Kind;
import com.bytechef.ee.automation.data.table.promotion.exception.DataTablePromotionErrorType;
import com.bytechef.exception.ConfigurationException;
import com.bytechef.platform.data.table.domain.ColumnSpec;
import com.bytechef.platform.data.table.domain.ColumnType;
import com.bytechef.platform.data.table.domain.LinkDeleteRule;
import com.bytechef.platform.data.table.domain.LinkSpec;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
class DataTableSchemaDiffTest {

    private static final String TABLE_NAME = "orders";

    @Test
    void testMissingTargetCreatesTableAndAddsEveryColumn() {
        List<DataTableSchemaChange> schemaChanges = DataTableSchemaDiff.diff(
            TABLE_NAME, null,
            List.of(new ColumnSpec("title", ColumnType.STRING), new ColumnSpec("amount", ColumnType.NUMBER)));

        assertThat(schemaChanges).containsExactly(
            new DataTableSchemaChange(TABLE_NAME, null, Kind.CREATE_TABLE, null, null, false),
            new DataTableSchemaChange(TABLE_NAME, "title", Kind.ADD_COLUMN, null, "STRING", false),
            new DataTableSchemaChange(TABLE_NAME, "amount", Kind.ADD_COLUMN, null, "NUMBER", false));
    }

    @Test
    void testExtraTargetColumnIsDropped() {
        List<DataTableSchemaChange> schemaChanges = DataTableSchemaDiff.diff(
            TABLE_NAME,
            List.of(new ColumnSpec("title", ColumnType.STRING), new ColumnSpec("legacy", ColumnType.DATE)),
            List.of(new ColumnSpec("title", ColumnType.STRING)));

        assertThat(schemaChanges).containsExactly(
            new DataTableSchemaChange(TABLE_NAME, "legacy", Kind.DROP_COLUMN, "DATE", null, true));
    }

    @Test
    void testOnlyDroppedColumnsAreDestructive() {
        List<DataTableSchemaChange> schemaChanges = DataTableSchemaDiff.diff(
            TABLE_NAME, List.of(new ColumnSpec("legacy", ColumnType.DATE)),
            List.of(new ColumnSpec("title", ColumnType.STRING)));

        assertThat(schemaChanges)
            .extracting(DataTableSchemaChange::kind, DataTableSchemaChange::destructive)
            .containsExactlyInAnyOrder(tuple(Kind.DROP_COLUMN, true), tuple(Kind.ADD_COLUMN, false));
    }

    @Test
    void testDifferentTypeChangesColumnType() {
        List<DataTableSchemaChange> schemaChanges = DataTableSchemaDiff.diff(
            TABLE_NAME, List.of(new ColumnSpec("count", ColumnType.STRING)),
            List.of(new ColumnSpec("count", ColumnType.INTEGER)));

        assertThat(schemaChanges).containsExactly(
            new DataTableSchemaChange(TABLE_NAME, "count", Kind.CHANGE_COLUMN_TYPE, "STRING", "INTEGER", true));
    }

    @Test
    void testColumnsAreMatchedByNameIgnoringCase() {
        List<DataTableSchemaChange> schemaChanges = DataTableSchemaDiff.diff(
            TABLE_NAME, List.of(new ColumnSpec("Title", ColumnType.STRING)),
            List.of(new ColumnSpec("title", ColumnType.STRING)));

        assertThat(schemaChanges).isEmpty();
    }

    @Test
    void testSourceColumnsDifferingOnlyByCaseAreRefused() {
        List<ColumnSpec> sourceColumns = List.of(
            new ColumnSpec("title", ColumnType.STRING), new ColumnSpec("Title", ColumnType.INTEGER));

        assertThatThrownBy(() -> DataTableSchemaDiff.diff(TABLE_NAME, null, sourceColumns))
            .isInstanceOf(ConfigurationException.class)
            .hasMessageContaining("'title'")
            .hasMessageContaining("'Title'")
            .satisfies(throwable -> assertThat(((ConfigurationException) throwable).getErrorKey())
                .isEqualTo(DataTablePromotionErrorType.SCHEMA_CHANGE_FAILED.getErrorKey()));
    }

    @Test
    void testRenamedColumnIsDroppedAndAdded() {
        List<DataTableSchemaChange> schemaChanges = DataTableSchemaDiff.diff(
            TABLE_NAME, List.of(new ColumnSpec("name", ColumnType.STRING)),
            List.of(new ColumnSpec("full_name", ColumnType.STRING)));

        assertThat(schemaChanges).containsExactly(
            new DataTableSchemaChange(TABLE_NAME, "name", Kind.DROP_COLUMN, "STRING", null, true),
            new DataTableSchemaChange(TABLE_NAME, "full_name", Kind.ADD_COLUMN, null, "STRING", false));
    }

    @Test
    void testLinkWithDifferentTargetTableChangesLink() {
        List<DataTableSchemaChange> schemaChanges = DataTableSchemaDiff.diff(
            TABLE_NAME, List.of(linkColumn("customer", 1L, LinkDeleteRule.BLOCK, "name")),
            List.of(linkColumn("customer", 2L, LinkDeleteRule.BLOCK, "name")));

        assertThat(schemaChanges).containsExactly(
            new DataTableSchemaChange(TABLE_NAME, "customer", Kind.CHANGE_LINK, "LINK", "LINK", true));
    }

    @Test
    void testLinkWithDifferentDeleteRuleOrDisplayColumnChangesLink() {
        List<DataTableSchemaChange> schemaChanges = DataTableSchemaDiff.diff(
            TABLE_NAME,
            List.of(
                linkColumn("customer", 1L, LinkDeleteRule.BLOCK, "name"),
                linkColumn("supplier", 1L, LinkDeleteRule.BLOCK, "name")),
            List.of(
                linkColumn("customer", 1L, LinkDeleteRule.CLEAR, "name"),
                linkColumn("supplier", 1L, LinkDeleteRule.BLOCK, "code")));

        assertThat(schemaChanges)
            .extracting(DataTableSchemaChange::columnName, DataTableSchemaChange::kind)
            .containsExactly(
                tuple("customer", Kind.CHANGE_LINK),
                tuple("supplier", Kind.CHANGE_LINK));
    }

    @Test
    void testSameLinkIsUnchanged() {
        List<DataTableSchemaChange> schemaChanges = DataTableSchemaDiff.diff(
            TABLE_NAME, List.of(linkColumn("customer", 1L, LinkDeleteRule.BLOCK, "Name")),
            List.of(linkColumn("customer", 1L, LinkDeleteRule.BLOCK, "name")));

        assertThat(schemaChanges).isEmpty();
    }

    @Test
    void testLinkReplacingScalarIsDroppedAndAdded() {
        List<DataTableSchemaChange> schemaChanges = DataTableSchemaDiff.diff(
            TABLE_NAME, List.of(new ColumnSpec("customer", ColumnType.INTEGER)),
            List.of(linkColumn("customer", 1L, LinkDeleteRule.BLOCK, null)));

        assertThat(schemaChanges).containsExactly(
            new DataTableSchemaChange(TABLE_NAME, "customer", Kind.DROP_COLUMN, "INTEGER", null, true),
            new DataTableSchemaChange(TABLE_NAME, "customer", Kind.ADD_COLUMN, null, "LINK", false));
    }

    @Test
    void testScalarReplacingLinkIsDroppedAndAdded() {
        List<DataTableSchemaChange> schemaChanges = DataTableSchemaDiff.diff(
            TABLE_NAME, List.of(linkColumn("customer", 1L, LinkDeleteRule.BLOCK, null)),
            List.of(new ColumnSpec("customer", ColumnType.STRING)));

        assertThat(schemaChanges).containsExactly(
            new DataTableSchemaChange(TABLE_NAME, "customer", Kind.DROP_COLUMN, "LINK", null, true),
            new DataTableSchemaChange(TABLE_NAME, "customer", Kind.ADD_COLUMN, null, "STRING", false));
    }

    @Test
    void testReservedColumnsNeverAppear() {
        List<DataTableSchemaChange> createChanges = DataTableSchemaDiff.diff(
            TABLE_NAME, null,
            List.of(
                new ColumnSpec("id", ColumnType.INTEGER), new ColumnSpec("external_id", ColumnType.STRING),
                new ColumnSpec("title", ColumnType.STRING)));

        List<DataTableSchemaChange> updateChanges = DataTableSchemaDiff.diff(
            TABLE_NAME,
            List.of(new ColumnSpec("id", ColumnType.INTEGER), new ColumnSpec("EXTERNAL_ID", ColumnType.STRING)),
            List.of(new ColumnSpec("id", ColumnType.STRING), new ColumnSpec("title", ColumnType.STRING)));

        assertThat(createChanges)
            .extracting(DataTableSchemaChange::columnName)
            .containsExactly(null, "title");
        assertThat(updateChanges).containsExactly(
            new DataTableSchemaChange(TABLE_NAME, "title", Kind.ADD_COLUMN, null, "STRING", false));
    }

    @ParameterizedTest
    @CsvSource({
        "FILE, LINK", "LINK, FILE", "FILE, STRING", "STRING, FILE", "FILE, INTEGER", "INTEGER, FILE"
    })
    void testChangeToOrFromFileIsATypeChangeThatDropsNothing(ColumnType targetType, ColumnType sourceType) {
        List<DataTableSchemaChange> schemaChanges = DataTableSchemaDiff.diff(
            TABLE_NAME, List.of(column("photo", targetType)), List.of(column("photo", sourceType)));

        assertThat(schemaChanges).containsExactly(
            new DataTableSchemaChange(
                TABLE_NAME, "photo", Kind.CHANGE_COLUMN_TYPE, targetType.name(), sourceType.name(), false));
    }

    @Test
    void testSameFileColumnIsUnchanged() {
        List<DataTableSchemaChange> schemaChanges = DataTableSchemaDiff.diff(
            TABLE_NAME, List.of(column("photo", ColumnType.FILE)), List.of(column("photo", ColumnType.FILE)));

        assertThat(schemaChanges).isEmpty();
    }

    private static ColumnSpec column(String name, ColumnType columnType) {
        return columnType == ColumnType.LINK
            ? linkColumn(name, 1L, LinkDeleteRule.BLOCK, null) : new ColumnSpec(name, columnType);
    }

    private static ColumnSpec linkColumn(
        String name, long targetDataTableId, LinkDeleteRule onDelete, String displayColumnName) {

        return new ColumnSpec(
            name, ColumnType.LINK, new LinkSpec(targetDataTableId, onDelete, displayColumnName));
    }
}
