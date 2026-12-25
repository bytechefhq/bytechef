package com.bytechef.ee.automation.app.public_.web.rest.model;

import java.net.URI;
import java.util.Objects;
import com.bytechef.ee.automation.app.public_.web.rest.model.AppTableColumnTypeModel;
import com.bytechef.ee.automation.app.public_.web.rest.model.AppTableLinkModel;
import com.bytechef.ee.automation.app.public_.web.rest.model.AppTableOperationModel;
import com.bytechef.ee.automation.app.public_.web.rest.model.AppTableRowsModel;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonTypeName;
import com.fasterxml.jackson.annotation.JsonValue;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.lang.Nullable;
import org.openapitools.jackson.nullable.JsonNullable;
import java.time.OffsetDateTime;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import io.swagger.v3.oas.annotations.media.Schema;


import java.util.*;
import jakarta.annotation.Generated;

/**
 * A data table the calling app may reach, for one kind of rows.
 */

@Schema(name = "AppTable", description = "A data table the calling app may reach, for one kind of rows.")
@JsonTypeName("AppTable")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-25T12:27:30.672479+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class AppTableModel {

  private String tableKey;

  private AppTableRowsModel rows;

  private Boolean available;

  private Map<String, AppTableColumnTypeModel> columns = new HashMap<>();

  private List<String> writableColumns = new ArrayList<>();

  private List<AppTableOperationModel> operations = new ArrayList<>();

  private Map<String, @Valid AppTableLinkModel> links = new HashMap<>();

  private Boolean needsUser;

  public AppTableModel() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public AppTableModel(String tableKey, AppTableRowsModel rows, Boolean available, Map<String, AppTableColumnTypeModel> columns, List<String> writableColumns, List<AppTableOperationModel> operations, Map<String, @Valid AppTableLinkModel> links, Boolean needsUser) {
    this.tableKey = tableKey;
    this.rows = rows;
    this.available = available;
    this.columns = columns;
    this.writableColumns = writableColumns;
    this.operations = operations;
    this.links = links;
    this.needsUser = needsUser;
  }

  public AppTableModel tableKey(String tableKey) {
    this.tableKey = tableKey;
    return this;
  }

  /**
   * Get tableKey
   * @return tableKey
   */
  @NotNull 
  @Schema(name = "tableKey", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("tableKey")
  public String getTableKey() {
    return tableKey;
  }

  @JsonProperty("tableKey")
  public void setTableKey(String tableKey) {
    this.tableKey = tableKey;
  }

  public AppTableModel rows(AppTableRowsModel rows) {
    this.rows = rows;
    return this;
  }

  /**
   * Get rows
   * @return rows
   */
  @NotNull @Valid 
  @Schema(name = "rows", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("rows")
  public AppTableRowsModel getRows() {
    return rows;
  }

  @JsonProperty("rows")
  public void setRows(AppTableRowsModel rows) {
    this.rows = rows;
  }

  public AppTableModel available(Boolean available) {
    this.available = available;
    return this;
  }

  /**
   * False when the table is gone or no longer fits what was confirmed for the app; calls then fail with 409.
   * @return available
   */
  @NotNull 
  @Schema(name = "available", description = "False when the table is gone or no longer fits what was confirmed for the app; calls then fail with 409.", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("available")
  public Boolean getAvailable() {
    return available;
  }

  @JsonProperty("available")
  public void setAvailable(Boolean available) {
    this.available = available;
  }

  public AppTableModel columns(Map<String, AppTableColumnTypeModel> columns) {
    this.columns = columns;
    return this;
  }

  public AppTableModel putColumnsItem(String key, AppTableColumnTypeModel columnsItem) {
    if (this.columns == null) {
      this.columns = new HashMap<>();
    }
    this.columns.put(key, columnsItem);
    return this;
  }

  /**
   * The columns that 'list' returns, with their types. Without the operation READ, the columns the app named.
   * @return columns
   */
  @NotNull 
  @Schema(name = "columns", description = "The columns that 'list' returns, with their types. Without the operation READ, the columns the app named.", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("columns")
  public Map<String, AppTableColumnTypeModel> getColumns() {
    return columns;
  }

  @JsonProperty("columns")
  public void setColumns(Map<String, AppTableColumnTypeModel> columns) {
    this.columns = columns;
  }

  public AppTableModel writableColumns(List<String> writableColumns) {
    this.writableColumns = writableColumns;
    return this;
  }

  public AppTableModel addWritableColumnsItem(String writableColumnsItem) {
    if (this.writableColumns == null) {
      this.writableColumns = new ArrayList<>();
    }
    this.writableColumns.add(writableColumnsItem);
    return this;
  }

  /**
   * Get writableColumns
   * @return writableColumns
   */
  @NotNull 
  @Schema(name = "writableColumns", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("writableColumns")
  public List<String> getWritableColumns() {
    return writableColumns;
  }

  @JsonProperty("writableColumns")
  public void setWritableColumns(List<String> writableColumns) {
    this.writableColumns = writableColumns;
  }

  public AppTableModel operations(List<AppTableOperationModel> operations) {
    this.operations = operations;
    return this;
  }

  public AppTableModel addOperationsItem(AppTableOperationModel operationsItem) {
    if (this.operations == null) {
      this.operations = new ArrayList<>();
    }
    this.operations.add(operationsItem);
    return this;
  }

  /**
   * Get operations
   * @return operations
   */
  @NotNull 
  @Schema(name = "operations", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("operations")
  public List<AppTableOperationModel> getOperations() {
    return operations;
  }

  @JsonProperty("operations")
  public void setOperations(List<AppTableOperationModel> operations) {
    this.operations = operations;
  }

  public AppTableModel links(Map<String, @Valid AppTableLinkModel> links) {
    this.links = links;
    return this;
  }

  public AppTableModel putLinksItem(String key, AppTableLinkModel linksItem) {
    if (this.links == null) {
      this.links = new HashMap<>();
    }
    this.links.put(key, linksItem);
    return this;
  }

  /**
   * What the app sees of the row a link column points to, by link column.
   * @return links
   */
  @NotNull 
  @Schema(name = "links", description = "What the app sees of the row a link column points to, by link column.", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("links")
  public Map<String, @Valid AppTableLinkModel> getLinks() {
    return links;
  }

  @JsonProperty("links")
  public void setLinks(Map<String, @Valid AppTableLinkModel> links) {
    this.links = links;
  }

  public AppTableModel needsUser(Boolean needsUser) {
    this.needsUser = needsUser;
    return this;
  }

  /**
   * True when the calls need a signed-in person; without one they fail with 401 APP_USER_REQUIRED.
   * @return needsUser
   */
  @NotNull 
  @Schema(name = "needsUser", description = "True when the calls need a signed-in person; without one they fail with 401 APP_USER_REQUIRED.", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("needsUser")
  public Boolean getNeedsUser() {
    return needsUser;
  }

  @JsonProperty("needsUser")
  public void setNeedsUser(Boolean needsUser) {
    this.needsUser = needsUser;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    AppTableModel appTable = (AppTableModel) o;
    return Objects.equals(this.tableKey, appTable.tableKey) &&
        Objects.equals(this.rows, appTable.rows) &&
        Objects.equals(this.available, appTable.available) &&
        Objects.equals(this.columns, appTable.columns) &&
        Objects.equals(this.writableColumns, appTable.writableColumns) &&
        Objects.equals(this.operations, appTable.operations) &&
        Objects.equals(this.links, appTable.links) &&
        Objects.equals(this.needsUser, appTable.needsUser);
  }

  @Override
  public int hashCode() {
    return Objects.hash(tableKey, rows, available, columns, writableColumns, operations, links, needsUser);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class AppTableModel {\n");
    sb.append("    tableKey: ").append(toIndentedString(tableKey)).append("\n");
    sb.append("    rows: ").append(toIndentedString(rows)).append("\n");
    sb.append("    available: ").append(toIndentedString(available)).append("\n");
    sb.append("    columns: ").append(toIndentedString(columns)).append("\n");
    sb.append("    writableColumns: ").append(toIndentedString(writableColumns)).append("\n");
    sb.append("    operations: ").append(toIndentedString(operations)).append("\n");
    sb.append("    links: ").append(toIndentedString(links)).append("\n");
    sb.append("    needsUser: ").append(toIndentedString(needsUser)).append("\n");
    sb.append("}");
    return sb.toString();
  }

  /**
   * Convert the given object to string with each line indented by 4 spaces
   * (except the first line).
   */
  private String toIndentedString(@Nullable Object o) {
    return o == null ? "null" : o.toString().replace("\n", "\n    ");
  }
}

