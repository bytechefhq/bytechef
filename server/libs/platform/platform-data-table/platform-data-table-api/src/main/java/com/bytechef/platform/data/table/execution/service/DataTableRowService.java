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

package com.bytechef.platform.data.table.execution.service;

import com.bytechef.platform.data.table.execution.domain.CreateStrategy;
import com.bytechef.platform.data.table.execution.domain.DataTableRow;
import com.bytechef.platform.data.table.execution.domain.DataTableRowConditions;
import com.bytechef.platform.data.table.execution.domain.DataTableRowGroups;
import com.bytechef.platform.data.table.execution.domain.DataTableRowSort;
import com.bytechef.platform.data.table.execution.domain.DataTableRowSummary;
import com.bytechef.platform.data.table.execution.domain.ExternalIdPatch;
import com.bytechef.platform.data.table.execution.domain.NewRow;
import com.bytechef.platform.data.table.execution.domain.UpsertResult;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * Service for managing data table row operations (CRUD and CSV import/export).
 *
 * <p>
 * This service handles all data manipulation operations on dynamic data tables, while the structure (DDL) operations
 * are managed by {@link com.bytechef.platform.data.table.configuration.service.DataTableService}.
 * </p>
 *
 * @author Ivica Cardic
 */
public interface DataTableRowService {

    /**
     * Deletes a row by id.
     *
     * @param id            the row id
     * @param environmentId the environment ID
     * @return true if a row was deleted, false if no row with that id exists
     */
    boolean deleteRow(long dataTableId, long id, long environmentId);

    /**
     * Deletes every row of the table in one transaction. One deleted event holding every deleted row is published;
     * webhooks are called once the transaction commits. When the table is empty, nothing is published and an empty list
     * is returned.
     *
     * @param environmentId the environment ID
     * @return the deleted rows ordered by id
     */
    List<DataTableRow> deleteAllRows(long dataTableId, long environmentId);

    /**
     * Deletes every row that satisfies the given conditions in one transaction. One deleted event holding every deleted
     * row is published; webhooks are called once the transaction commits. When no row matches, nothing is deleted and
     * an empty list is returned.
     *
     * @param conditions    the conditions selecting the rows to delete; must contain at least one condition
     * @param environmentId the environment ID
     * @return the deleted rows ordered by id
     * @throws IllegalArgumentException if the conditions contain no condition, a filter names an unknown column, has a
     *                                  value that is not valid for the column type, or uses a text operation on a
     *                                  non-text column
     */
    List<DataTableRow> deleteRows(long dataTableId, DataTableRowConditions conditions, long environmentId);

    /**
     * Gets a single row by its id.
     *
     * @param id            the row id
     * @param environmentId the environment ID
     * @return the row if found, null otherwise
     */
    @Nullable
    DataTableRow getRow(long dataTableId, long id, long environmentId);

    @Nullable
    DataTableRow getRow(long dataTableId, long id, List<String> expand, long environmentId);

    /**
     * Inserts a row with provided values. Returns the created row including generated id.
     *
     * @param values        column name to value map; an id key and keys naming no column are ignored, a null value
     *                      stores null and a blank value stores an empty string in a text column and null otherwise
     * @param environmentId the environment ID
     * @return the created row with generated id
     * @throws IllegalArgumentException if a value is not valid for the column type, or there are keys other than id and
     *                                  none of them names a column
     */
    DataTableRow insertRow(long dataTableId, Map<String, Object> values, long environmentId);

    /**
     * Inserts rows in one transaction: a row that is not valid stops the insert and no row is inserted. One created
     * event holding every inserted row is published; webhooks are called once the transaction commits.
     *
     * @param rowValues     one column name to value map per row, with the same rules as {@link #insertRow}
     * @param environmentId the environment ID
     * @return the created rows with generated ids, in the given order
     * @throws IllegalArgumentException if a value is not valid for the column type; the message names the row
     */
    List<DataTableRow> insertRows(long dataTableId, List<Map<String, Object>> rowValues, long environmentId);

    /**
     * Lists rows of a dynamic table ordered by id ascending, with pagination.
     *
     * @param limit         maximum number of rows to return; must not be negative
     * @param offset        number of rows to skip; must not be negative
     * @param environmentId the environment ID
     * @return list of rows with their data
     * @throws IllegalArgumentException if limit or offset is negative
     */
    List<DataTableRow> listRows(long dataTableId, int limit, int offset, long environmentId);

    /**
     * Lists rows of a dynamic table that satisfy the given conditions, ordered by the given sort, with pagination.
     *
     * @param conditions    the conditions a row must satisfy; {@link DataTableRowConditions#matchAll()} returns every
     *                      row
     * @param sorts         the sort order, column by column; empty to order by id ascending
     * @param limit         maximum number of rows to return; must not be negative
     * @param offset        number of rows to skip; must not be negative
     * @param environmentId the environment ID
     * @return list of matching rows with their data
     * @throws IllegalArgumentException if limit or offset is negative, a sort names an unknown column, or a filter
     *                                  names an unknown column, has a value that is not valid for the column type, or
     *                                  uses a text operation on a non-text column
     */
    List<DataTableRow> findRows(
        long dataTableId, DataTableRowConditions conditions, List<DataTableRowSort> sorts, int limit,
        int offset, long environmentId);

    List<DataTableRow> findRows(
        long dataTableId, DataTableRowConditions conditions, List<DataTableRowSort> sorts, int limit,
        int offset, List<String> expand, long environmentId);

    List<DataTableRow> findRows(
        long dataTableId, DataTableRowConditions conditions, List<DataTableRowSort> sorts, int limit,
        int offset, Duration timeout, long environmentId);

    long countRows(long dataTableId, DataTableRowConditions conditions, long environmentId);

    long countRows(long dataTableId, DataTableRowConditions conditions, Duration timeout, long environmentId);

    DataTableRowGroups summarizeRows(
        long dataTableId, DataTableRowConditions conditions, DataTableRowSummary summary, Duration timeout,
        long environmentId);

    Optional<DataTableRow> fetchRowByExternalId(long dataTableId, String externalId, long environmentId);

    DataTableRow
        insertRow(long dataTableId, Map<String, Object> values, @Nullable String externalId, long environmentId);

    List<DataTableRow> insertRows(
        long dataTableId, List<NewRow> newRows, CreateStrategy createStrategy, long environmentId);

    DataTableRow updateRow(
        long dataTableId, long id, Map<String, Object> values, @Nullable ExternalIdPatch externalIdPatch,
        long environmentId);

    UpsertResult upsertRow(long dataTableId, String externalId, Map<String, Object> values, long environmentId);

    /**
     * Exports the entire table (excluding the primary key column 'id' in the header) as CSV text. The first row is a
     * header with column names in their physical order.
     *
     * @param environmentId the environment ID
     * @return CSV text representation of all rows
     */
    String exportCsv(long dataTableId, long environmentId);

    /**
     * Imports CSV text into the table. The CSV must contain a header row with column names matching existing columns
     * (case-insensitive). Unknown columns are ignored. The 'id' column, if present, is ignored, and an 'external_id'
     * column keys each row. The import runs in one transaction: a cell that is not valid for its column type stops the
     * import and no row is imported.
     *
     * @param csv           CSV text with header row
     * @param environmentId the environment ID
     * @return the number of imported rows
     * @throws IllegalArgumentException if the header matches no column of the table, or a cell is not valid for its
     *                                  column type; the message names the CSV line
     */
    int importCsv(long dataTableId, String csv, long environmentId);

    /**
     * Updates a row by its stable id. Returns the updated row.
     *
     * @param id            the row id
     * @param values        column name to value map (only provided columns will be updated); an id key and keys naming
     *                      no column are ignored, a null value sets the column to null and a blank value clears it,
     *                      leaving an empty string in a text column and null otherwise
     * @param environmentId the environment ID
     * @return the updated row
     * @throws IllegalArgumentException if a value is not valid for the column type, there are keys other than id and
     *                                  none of them names a column, or no row with that id exists
     */
    DataTableRow updateRow(long dataTableId, long id, Map<String, Object> values, long environmentId);

    /**
     * Updates every row that satisfies the given conditions in one transaction. One updated event holding every updated
     * row is published; webhooks are called once the transaction commits. When no row matches, nothing is updated and
     * an empty list is returned.
     *
     * @param conditions    the conditions selecting the rows to update; must contain at least one condition
     * @param values        column name to value map; at least one column is required, and values must not be null or
     *                      blank
     * @param environmentId the environment ID
     * @return the updated rows ordered by id
     * @throws IllegalArgumentException if the conditions contain no condition, no column value is given, a filter is
     *                                  invalid, or a value names id or an unknown column, is null or blank, or is not
     *                                  valid for the column type
     */
    List<DataTableRow> updateRows(
        long dataTableId, DataTableRowConditions conditions, Map<String, Object> values, long environmentId);
}
