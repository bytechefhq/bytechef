package com.bytechef.ee.automation.app.public_.web.rest.management.model;

import java.net.URI;
import java.util.Objects;
import com.bytechef.ee.automation.app.public_.web.rest.management.model.AppDataTableOperationModel;
import com.bytechef.ee.automation.app.public_.web.rest.management.model.AppLinkNeedModel;
import com.bytechef.ee.automation.app.public_.web.rest.management.model.AppServerSetValueModel;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonTypeName;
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
 * A data table the app reads or writes, with the columns and operations it uses.
 */

@Schema(name = "AppTableNeed", description = "A data table the app reads or writes, with the columns and operations it uses.")
@JsonTypeName("AppTableNeed")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-26T22:57:10.331086+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class AppTableNeedModel {

  private String tableName;

  private Map<String, String> columns = new HashMap<>();

  private List<AppDataTableOperationModel> operations = new ArrayList<>();

  private @Nullable String ownerColumn;

  private List<String> writableColumns = new ArrayList<>();

  private Map<String, @Valid AppServerSetValueModel> serverSetValues = new HashMap<>();

  private Map<String, @Valid AppLinkNeedModel> links = new HashMap<>();

  public AppTableNeedModel() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public AppTableNeedModel(String tableName) {
    this.tableName = tableName;
  }

  public AppTableNeedModel tableName(String tableName) {
    this.tableName = tableName;
    return this;
  }

  /**
   * Get tableName
   * @return tableName
   */
  @NotNull 
  @Schema(name = "tableName", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("tableName")
  public String getTableName() {
    return tableName;
  }

  @JsonProperty("tableName")
  public void setTableName(String tableName) {
    this.tableName = tableName;
  }

  public AppTableNeedModel columns(Map<String, String> columns) {
    this.columns = columns;
    return this;
  }

  public AppTableNeedModel putColumnsItem(String key, String columnsItem) {
    if (this.columns == null) {
      this.columns = new HashMap<>();
    }
    this.columns.put(key, columnsItem);
    return this;
  }

  /**
   * The type of each column the app uses: STRING, NUMBER, INTEGER, DATE, DATE_TIME, BOOLEAN, LINK or FILE.
   * @return columns
   */
  
  @Schema(name = "columns", description = "The type of each column the app uses: STRING, NUMBER, INTEGER, DATE, DATE_TIME, BOOLEAN, LINK or FILE.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("columns")
  public Map<String, String> getColumns() {
    return columns;
  }

  @JsonProperty("columns")
  public void setColumns(Map<String, String> columns) {
    this.columns = columns;
  }

  public AppTableNeedModel operations(List<AppDataTableOperationModel> operations) {
    this.operations = operations;
    return this;
  }

  public AppTableNeedModel addOperationsItem(AppDataTableOperationModel operationsItem) {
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
  
  @Schema(name = "operations", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("operations")
  public List<AppDataTableOperationModel> getOperations() {
    return operations;
  }

  @JsonProperty("operations")
  public void setOperations(List<AppDataTableOperationModel> operations) {
    this.operations = operations;
  }

  public AppTableNeedModel ownerColumn(@Nullable String ownerColumn) {
    this.ownerColumn = ownerColumn;
    return this;
  }

  /**
   * Get ownerColumn
   * @return ownerColumn
   */
  
  @Schema(name = "ownerColumn", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("ownerColumn")
  public @Nullable String getOwnerColumn() {
    return ownerColumn;
  }

  @JsonProperty("ownerColumn")
  public void setOwnerColumn(@Nullable String ownerColumn) {
    this.ownerColumn = ownerColumn;
  }

  public AppTableNeedModel writableColumns(List<String> writableColumns) {
    this.writableColumns = writableColumns;
    return this;
  }

  public AppTableNeedModel addWritableColumnsItem(String writableColumnsItem) {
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
  
  @Schema(name = "writableColumns", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("writableColumns")
  public List<String> getWritableColumns() {
    return writableColumns;
  }

  @JsonProperty("writableColumns")
  public void setWritableColumns(List<String> writableColumns) {
    this.writableColumns = writableColumns;
  }

  public AppTableNeedModel serverSetValues(Map<String, @Valid AppServerSetValueModel> serverSetValues) {
    this.serverSetValues = serverSetValues;
    return this;
  }

  public AppTableNeedModel putServerSetValuesItem(String key, AppServerSetValueModel serverSetValuesItem) {
    if (this.serverSetValues == null) {
      this.serverSetValues = new HashMap<>();
    }
    this.serverSetValues.put(key, serverSetValuesItem);
    return this;
  }

  /**
   * Get serverSetValues
   * @return serverSetValues
   */
  
  @Schema(name = "serverSetValues", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("serverSetValues")
  public Map<String, @Valid AppServerSetValueModel> getServerSetValues() {
    return serverSetValues;
  }

  @JsonProperty("serverSetValues")
  public void setServerSetValues(Map<String, @Valid AppServerSetValueModel> serverSetValues) {
    this.serverSetValues = serverSetValues;
  }

  public AppTableNeedModel links(Map<String, @Valid AppLinkNeedModel> links) {
    this.links = links;
    return this;
  }

  public AppTableNeedModel putLinksItem(String key, AppLinkNeedModel linksItem) {
    if (this.links == null) {
      this.links = new HashMap<>();
    }
    this.links.put(key, linksItem);
    return this;
  }

  /**
   * What the app shows of the table each LINK column in columns points to, by column name.
   * @return links
   */
  
  @Schema(name = "links", description = "What the app shows of the table each LINK column in columns points to, by column name.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("links")
  public Map<String, @Valid AppLinkNeedModel> getLinks() {
    return links;
  }

  @JsonProperty("links")
  public void setLinks(Map<String, @Valid AppLinkNeedModel> links) {
    this.links = links;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    AppTableNeedModel appTableNeed = (AppTableNeedModel) o;
    return Objects.equals(this.tableName, appTableNeed.tableName) &&
        Objects.equals(this.columns, appTableNeed.columns) &&
        Objects.equals(this.operations, appTableNeed.operations) &&
        Objects.equals(this.ownerColumn, appTableNeed.ownerColumn) &&
        Objects.equals(this.writableColumns, appTableNeed.writableColumns) &&
        Objects.equals(this.serverSetValues, appTableNeed.serverSetValues) &&
        Objects.equals(this.links, appTableNeed.links);
  }

  @Override
  public int hashCode() {
    return Objects.hash(tableName, columns, operations, ownerColumn, writableColumns, serverSetValues, links);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class AppTableNeedModel {\n");
    sb.append("    tableName: ").append(toIndentedString(tableName)).append("\n");
    sb.append("    columns: ").append(toIndentedString(columns)).append("\n");
    sb.append("    operations: ").append(toIndentedString(operations)).append("\n");
    sb.append("    ownerColumn: ").append(toIndentedString(ownerColumn)).append("\n");
    sb.append("    writableColumns: ").append(toIndentedString(writableColumns)).append("\n");
    sb.append("    serverSetValues: ").append(toIndentedString(serverSetValues)).append("\n");
    sb.append("    links: ").append(toIndentedString(links)).append("\n");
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

