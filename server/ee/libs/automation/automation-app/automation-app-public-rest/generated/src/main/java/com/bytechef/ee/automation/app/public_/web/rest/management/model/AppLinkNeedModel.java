package com.bytechef.ee.automation.app.public_.web.rest.management.model;

import java.net.URI;
import java.util.Objects;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonTypeName;
import java.util.HashMap;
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
 * The linked table of a LINK column, with the columns the app shows of it.
 */

@Schema(name = "AppLinkNeed", description = "The linked table of a LINK column, with the columns the app shows of it.")
@JsonTypeName("AppLinkNeed")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-24T18:30:35.640166+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class AppLinkNeedModel {

  private String tableName;

  private Map<String, String> columns = new HashMap<>();

  private String labelColumn;

  public AppLinkNeedModel() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public AppLinkNeedModel(String tableName, Map<String, String> columns, String labelColumn) {
    this.tableName = tableName;
    this.columns = columns;
    this.labelColumn = labelColumn;
  }

  public AppLinkNeedModel tableName(String tableName) {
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

  public AppLinkNeedModel columns(Map<String, String> columns) {
    this.columns = columns;
    return this;
  }

  public AppLinkNeedModel putColumnsItem(String key, String columnsItem) {
    if (this.columns == null) {
      this.columns = new HashMap<>();
    }
    this.columns.put(key, columnsItem);
    return this;
  }

  /**
   * The type of each column of the linked table the app shows.
   * @return columns
   */
  @NotNull 
  @Schema(name = "columns", description = "The type of each column of the linked table the app shows.", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("columns")
  public Map<String, String> getColumns() {
    return columns;
  }

  @JsonProperty("columns")
  public void setColumns(Map<String, String> columns) {
    this.columns = columns;
  }

  public AppLinkNeedModel labelColumn(String labelColumn) {
    this.labelColumn = labelColumn;
    return this;
  }

  /**
   * The STRING column among columns that names a linked row.
   * @return labelColumn
   */
  @NotNull 
  @Schema(name = "labelColumn", description = "The STRING column among columns that names a linked row.", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("labelColumn")
  public String getLabelColumn() {
    return labelColumn;
  }

  @JsonProperty("labelColumn")
  public void setLabelColumn(String labelColumn) {
    this.labelColumn = labelColumn;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    AppLinkNeedModel appLinkNeed = (AppLinkNeedModel) o;
    return Objects.equals(this.tableName, appLinkNeed.tableName) &&
        Objects.equals(this.columns, appLinkNeed.columns) &&
        Objects.equals(this.labelColumn, appLinkNeed.labelColumn);
  }

  @Override
  public int hashCode() {
    return Objects.hash(tableName, columns, labelColumn);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class AppLinkNeedModel {\n");
    sb.append("    tableName: ").append(toIndentedString(tableName)).append("\n");
    sb.append("    columns: ").append(toIndentedString(columns)).append("\n");
    sb.append("    labelColumn: ").append(toIndentedString(labelColumn)).append("\n");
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

