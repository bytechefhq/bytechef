package com.bytechef.ee.automation.app.public_.web.rest.model;

import java.net.URI;
import java.util.Objects;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonTypeName;
import com.fasterxml.jackson.annotation.JsonValue;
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
 * AppTableGroupByModel
 */

@JsonTypeName("AppTableGroupBy")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-24T23:38:12.636904+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class AppTableGroupByModel {

  private String column;

  /**
   * The unit a date column is grouped by.
   */
  public enum UnitEnum {
    DAY("DAY"),
    
    WEEK("WEEK"),
    
    MONTH("MONTH"),
    
    QUARTER("QUARTER"),
    
    YEAR("YEAR");

    private final String value;

    UnitEnum(String value) {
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
    public static UnitEnum fromValue(String value) {
      for (UnitEnum b : UnitEnum.values()) {
        if (b.value.equals(value)) {
          return b;
        }
      }
      return null;
    }
  }

  private JsonNullable<UnitEnum> unit = JsonNullable.<UnitEnum>undefined();

  public AppTableGroupByModel() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public AppTableGroupByModel(String column) {
    this.column = column;
  }

  public AppTableGroupByModel column(String column) {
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

  public AppTableGroupByModel unit(UnitEnum unit) {
    this.unit = JsonNullable.of(unit);
    return this;
  }

  /**
   * The unit a date column is grouped by.
   * @return unit
   */
  
  @Schema(name = "unit", description = "The unit a date column is grouped by.", requiredMode = Schema.RequiredMode.NOT_REQUIRED, nullable = true)
  @JsonProperty("unit")
  public JsonNullable<UnitEnum> getUnit() {
    return unit;
  }

  public void setUnit(JsonNullable<UnitEnum> unit) {
    this.unit = unit;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    AppTableGroupByModel appTableGroupBy = (AppTableGroupByModel) o;
    return Objects.equals(this.column, appTableGroupBy.column) &&
        equalsNullable(this.unit, appTableGroupBy.unit);
  }

  private static <T> boolean equalsNullable(JsonNullable<T> a, JsonNullable<T> b) {
    return a == b || (a != null && b != null && a.isPresent() && b.isPresent() && Objects.deepEquals(a.get(), b.get()));
  }

  @Override
  public int hashCode() {
    return Objects.hash(column, hashCodeNullable(unit));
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
    sb.append("class AppTableGroupByModel {\n");
    sb.append("    column: ").append(toIndentedString(column)).append("\n");
    sb.append("    unit: ").append(toIndentedString(unit)).append("\n");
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

