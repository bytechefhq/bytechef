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
 * AppTableMeasureModel
 */

@JsonTypeName("AppTableMeasure")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-24T23:38:12.636904+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class AppTableMeasureModel {

  private String name;

  /**
   * Gets or Sets function
   */
  public enum FunctionEnum {
    AVERAGE("AVERAGE"),
    
    COUNT("COUNT"),
    
    MAXIMUM("MAXIMUM"),
    
    MINIMUM("MINIMUM"),
    
    SUM("SUM");

    private final String value;

    FunctionEnum(String value) {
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
    public static FunctionEnum fromValue(String value) {
      for (FunctionEnum b : FunctionEnum.values()) {
        if (b.value.equals(value)) {
          return b;
        }
      }
      throw new IllegalArgumentException("Unexpected value '" + value + "'");
    }
  }

  private FunctionEnum function;

  private JsonNullable<String> column = JsonNullable.<String>undefined();

  public AppTableMeasureModel() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public AppTableMeasureModel(String name, FunctionEnum function) {
    this.name = name;
    this.function = function;
  }

  public AppTableMeasureModel name(String name) {
    this.name = name;
    return this;
  }

  /**
   * Get name
   * @return name
   */
  @NotNull @Size(max = 100) 
  @Schema(name = "name", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("name")
  public String getName() {
    return name;
  }

  @JsonProperty("name")
  public void setName(String name) {
    this.name = name;
  }

  public AppTableMeasureModel function(FunctionEnum function) {
    this.function = function;
    return this;
  }

  /**
   * Get function
   * @return function
   */
  @NotNull 
  @Schema(name = "function", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("function")
  public FunctionEnum getFunction() {
    return function;
  }

  @JsonProperty("function")
  public void setFunction(FunctionEnum function) {
    this.function = function;
  }

  public AppTableMeasureModel column(String column) {
    this.column = JsonNullable.of(column);
    return this;
  }

  /**
   * Required for every function but COUNT, which takes none.
   * @return column
   */
  
  @Schema(name = "column", description = "Required for every function but COUNT, which takes none.", requiredMode = Schema.RequiredMode.NOT_REQUIRED, nullable = true)
  @JsonProperty("column")
  public JsonNullable<String> getColumn() {
    return column;
  }

  public void setColumn(JsonNullable<String> column) {
    this.column = column;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    AppTableMeasureModel appTableMeasure = (AppTableMeasureModel) o;
    return Objects.equals(this.name, appTableMeasure.name) &&
        Objects.equals(this.function, appTableMeasure.function) &&
        equalsNullable(this.column, appTableMeasure.column);
  }

  private static <T> boolean equalsNullable(JsonNullable<T> a, JsonNullable<T> b) {
    return a == b || (a != null && b != null && a.isPresent() && b.isPresent() && Objects.deepEquals(a.get(), b.get()));
  }

  @Override
  public int hashCode() {
    return Objects.hash(name, function, hashCodeNullable(column));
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
    sb.append("class AppTableMeasureModel {\n");
    sb.append("    name: ").append(toIndentedString(name)).append("\n");
    sb.append("    function: ").append(toIndentedString(function)).append("\n");
    sb.append("    column: ").append(toIndentedString(column)).append("\n");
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

