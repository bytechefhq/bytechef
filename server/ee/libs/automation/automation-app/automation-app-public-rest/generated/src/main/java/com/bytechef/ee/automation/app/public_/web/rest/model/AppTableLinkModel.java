package com.bytechef.ee.automation.app.public_.web.rest.model;

import java.net.URI;
import java.util.Objects;
import com.bytechef.ee.automation.app.public_.web.rest.model.AppTableColumnTypeModel;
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
 * AppTableLinkModel
 */

@JsonTypeName("AppTableLink")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-24T23:38:12.636904+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class AppTableLinkModel {

  private Map<String, AppTableColumnTypeModel> columns = new HashMap<>();

  private String labelColumn;

  public AppTableLinkModel() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public AppTableLinkModel(Map<String, AppTableColumnTypeModel> columns, String labelColumn) {
    this.columns = columns;
    this.labelColumn = labelColumn;
  }

  public AppTableLinkModel columns(Map<String, AppTableColumnTypeModel> columns) {
    this.columns = columns;
    return this;
  }

  public AppTableLinkModel putColumnsItem(String key, AppTableColumnTypeModel columnsItem) {
    if (this.columns == null) {
      this.columns = new HashMap<>();
    }
    this.columns.put(key, columnsItem);
    return this;
  }

  /**
   * Get columns
   * @return columns
   */
  @NotNull 
  @Schema(name = "columns", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("columns")
  public Map<String, AppTableColumnTypeModel> getColumns() {
    return columns;
  }

  @JsonProperty("columns")
  public void setColumns(Map<String, AppTableColumnTypeModel> columns) {
    this.columns = columns;
  }

  public AppTableLinkModel labelColumn(String labelColumn) {
    this.labelColumn = labelColumn;
    return this;
  }

  /**
   * Get labelColumn
   * @return labelColumn
   */
  @NotNull 
  @Schema(name = "labelColumn", requiredMode = Schema.RequiredMode.REQUIRED)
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
    AppTableLinkModel appTableLink = (AppTableLinkModel) o;
    return Objects.equals(this.columns, appTableLink.columns) &&
        Objects.equals(this.labelColumn, appTableLink.labelColumn);
  }

  @Override
  public int hashCode() {
    return Objects.hash(columns, labelColumn);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class AppTableLinkModel {\n");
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

