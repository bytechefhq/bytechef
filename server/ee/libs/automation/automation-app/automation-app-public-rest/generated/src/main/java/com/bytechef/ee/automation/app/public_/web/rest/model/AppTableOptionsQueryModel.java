package com.bytechef.ee.automation.app.public_.web.rest.model;

import java.net.URI;
import java.util.Objects;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonTypeName;
import java.util.Arrays;
import org.openapitools.jackson.nullable.JsonNullable;
import org.springframework.lang.Nullable;
import java.util.NoSuchElementException;
import org.openapitools.jackson.nullable.JsonNullable;
import java.time.OffsetDateTime;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import io.swagger.v3.oas.annotations.media.Schema;


import java.util.*;
import jakarta.annotation.Generated;

/**
 * AppTableOptionsQueryModel
 */

@JsonTypeName("AppTableOptionsQuery")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-24T23:38:12.636904+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class AppTableOptionsQueryModel {

  private String column;

  private JsonNullable<@Size(max = 200) String> search = JsonNullable.<String>undefined();

  private Integer limit = 50;

  private Integer offset = 0;

  public AppTableOptionsQueryModel() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public AppTableOptionsQueryModel(String column) {
    this.column = column;
  }

  public AppTableOptionsQueryModel column(String column) {
    this.column = column;
    return this;
  }

  /**
   * A writable link column.
   * @return column
   */
  @NotNull 
  @Schema(name = "column", description = "A writable link column.", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("column")
  public String getColumn() {
    return column;
  }

  @JsonProperty("column")
  public void setColumn(String column) {
    this.column = column;
  }

  public AppTableOptionsQueryModel search(String search) {
    this.search = JsonNullable.of(search);
    return this;
  }

  /**
   * Text the label must contain.
   * @return search
   */
  @Size(max = 200) 
  @Schema(name = "search", description = "Text the label must contain.", requiredMode = Schema.RequiredMode.NOT_REQUIRED, nullable = true)
  @JsonProperty("search")
  public JsonNullable<@Size(max = 200) String> getSearch() {
    return search;
  }

  public void setSearch(JsonNullable<String> search) {
    this.search = search;
  }

  public AppTableOptionsQueryModel limit(Integer limit) {
    this.limit = limit;
    return this;
  }

  /**
   * Get limit
   * minimum: 1
   * maximum: 50
   * @return limit
   */
  @Min(value = 1) @Max(value = 50) 
  @Schema(name = "limit", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("limit")
  public Integer getLimit() {
    return limit;
  }

  @JsonProperty("limit")
  public void setLimit(Integer limit) {
    this.limit = limit;
  }

  public AppTableOptionsQueryModel offset(Integer offset) {
    this.offset = offset;
    return this;
  }

  /**
   * Get offset
   * minimum: 0
   * maximum: 10000
   * @return offset
   */
  @Min(value = 0) @Max(value = 10000) 
  @Schema(name = "offset", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("offset")
  public Integer getOffset() {
    return offset;
  }

  @JsonProperty("offset")
  public void setOffset(Integer offset) {
    this.offset = offset;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    AppTableOptionsQueryModel appTableOptionsQuery = (AppTableOptionsQueryModel) o;
    return Objects.equals(this.column, appTableOptionsQuery.column) &&
        equalsNullable(this.search, appTableOptionsQuery.search) &&
        Objects.equals(this.limit, appTableOptionsQuery.limit) &&
        Objects.equals(this.offset, appTableOptionsQuery.offset);
  }

  private static <T> boolean equalsNullable(JsonNullable<T> a, JsonNullable<T> b) {
    return a == b || (a != null && b != null && a.isPresent() && b.isPresent() && Objects.deepEquals(a.get(), b.get()));
  }

  @Override
  public int hashCode() {
    return Objects.hash(column, hashCodeNullable(search), limit, offset);
  }

  private static <T> int hashCodeNullable(JsonNullable<T> a) {
    if (a == null) {
      return 1;
    }
    return a.isPresent() ? Arrays.deepHashCode(new Object[]{a.get()}) : 31;
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class AppTableOptionsQueryModel {\n");
    sb.append("    column: ").append(toIndentedString(column)).append("\n");
    sb.append("    search: ").append(toIndentedString(search)).append("\n");
    sb.append("    limit: ").append(toIndentedString(limit)).append("\n");
    sb.append("    offset: ").append(toIndentedString(offset)).append("\n");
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

