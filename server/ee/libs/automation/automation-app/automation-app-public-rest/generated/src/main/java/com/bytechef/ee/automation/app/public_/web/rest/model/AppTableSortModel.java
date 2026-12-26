package com.bytechef.ee.automation.app.public_.web.rest.model;

import java.net.URI;
import java.util.Objects;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonTypeName;
import com.fasterxml.jackson.annotation.JsonValue;
import org.springframework.lang.Nullable;
import org.openapitools.jackson.nullable.JsonNullable;
import java.time.OffsetDateTime;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import io.swagger.v3.oas.annotations.media.Schema;


import java.util.*;
import jakarta.annotation.Generated;

/**
 * AppTableSortModel
 */

@JsonTypeName("AppTableSort")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-24T23:38:12.636904+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class AppTableSortModel {

  private String column;

  /**
   * Gets or Sets direction
   */
  public enum DirectionEnum {
    ASC("ASC"),
    
    DESC("DESC");

    private final String value;

    DirectionEnum(String value) {
      this.value = value;
    }

    @JsonValue
    public String getValue() {
      return value;
    }

    @Override
    public String toString() {
      return String.valueOf(value);
    }

    @JsonCreator
    public static DirectionEnum fromValue(String value) {
      for (DirectionEnum b : DirectionEnum.values()) {
        if (b.value.equals(value)) {
          return b;
        }
      }
      throw new IllegalArgumentException("Unexpected value '" + value + "'");
    }
  }

  private DirectionEnum direction;

  public AppTableSortModel() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public AppTableSortModel(String column, DirectionEnum direction) {
    this.column = column;
    this.direction = direction;
  }

  public AppTableSortModel column(String column) {
    this.column = column;
    return this;
  }

  /**
   * Get column
   * @return column
   */
  @NotNull 
  @Schema(name = "column", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("column")
  public String getColumn() {
    return column;
  }

  @JsonProperty("column")
  public void setColumn(String column) {
    this.column = column;
  }

  public AppTableSortModel direction(DirectionEnum direction) {
    this.direction = direction;
    return this;
  }

  /**
   * Get direction
   * @return direction
   */
  @NotNull 
  @Schema(name = "direction", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("direction")
  public DirectionEnum getDirection() {
    return direction;
  }

  @JsonProperty("direction")
  public void setDirection(DirectionEnum direction) {
    this.direction = direction;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    AppTableSortModel appTableSort = (AppTableSortModel) o;
    return Objects.equals(this.column, appTableSort.column) &&
        Objects.equals(this.direction, appTableSort.direction);
  }

  @Override
  public int hashCode() {
    return Objects.hash(column, direction);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class AppTableSortModel {\n");
    sb.append("    column: ").append(toIndentedString(column)).append("\n");
    sb.append("    direction: ").append(toIndentedString(direction)).append("\n");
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

