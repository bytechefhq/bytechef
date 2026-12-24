package com.bytechef.ee.automation.app.public_.web.rest.model;

import java.net.URI;
import java.util.Objects;
import com.bytechef.ee.automation.app.public_.web.rest.model.AppTableRowModel;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonTypeName;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.springframework.lang.Nullable;
import org.openapitools.jackson.nullable.JsonNullable;
import java.time.OffsetDateTime;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import io.swagger.v3.oas.annotations.media.Schema;


import java.util.*;
import jakarta.annotation.Generated;

/**
 * AppTablePageModel
 */

@JsonTypeName("AppTablePage")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-24T23:38:12.636904+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class AppTablePageModel {

  private List<AppTableRowModel> rows = new ArrayList<>();

  private Long total;

  public AppTablePageModel() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public AppTablePageModel(List<AppTableRowModel> rows, Long total) {
    this.rows = rows;
    this.total = total;
  }

  public AppTablePageModel rows(List<AppTableRowModel> rows) {
    this.rows = rows;
    return this;
  }

  public AppTablePageModel addRowsItem(AppTableRowModel rowsItem) {
    if (this.rows == null) {
      this.rows = new ArrayList<>();
    }
    this.rows.add(rowsItem);
    return this;
  }

  /**
   * Get rows
   * @return rows
   */
  @NotNull 
  @Schema(name = "rows", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("rows")
  public List<AppTableRowModel> getRows() {
    return rows;
  }

  @JsonProperty("rows")
  public void setRows(List<AppTableRowModel> rows) {
    this.rows = rows;
  }

  public AppTablePageModel total(Long total) {
    this.total = total;
    return this;
  }

  /**
   * The number of rows that fit the conditions, on all pages.
   * @return total
   */
  @NotNull 
  @Schema(name = "total", description = "The number of rows that fit the conditions, on all pages.", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("total")
  public Long getTotal() {
    return total;
  }

  @JsonProperty("total")
  public void setTotal(Long total) {
    this.total = total;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    AppTablePageModel appTablePage = (AppTablePageModel) o;
    return Objects.equals(this.rows, appTablePage.rows) &&
        Objects.equals(this.total, appTablePage.total);
  }

  @Override
  public int hashCode() {
    return Objects.hash(rows, total);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class AppTablePageModel {\n");
    sb.append("    rows: ").append(toIndentedString(rows)).append("\n");
    sb.append("    total: ").append(toIndentedString(total)).append("\n");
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

