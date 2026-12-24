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
 * AppTableConditionModel
 */

@JsonTypeName("AppTableCondition")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-24T23:38:12.636904+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class AppTableConditionModel {

  private String column;

  /**
   * Gets or Sets operation
   */
  public enum OperationEnum {
    EQUALS("EQUALS"),
    
    EQUALS_IGNORE_CASE("EQUALS_IGNORE_CASE"),
    
    NOT_EQUALS("NOT_EQUALS"),
    
    CONTAINS("CONTAINS"),
    
    CONTAINS_IGNORE_CASE("CONTAINS_IGNORE_CASE"),
    
    NOT_CONTAINS("NOT_CONTAINS"),
    
    STARTS_WITH("STARTS_WITH"),
    
    ENDS_WITH("ENDS_WITH"),
    
    GREATER("GREATER"),
    
    GREATER_EQUALS("GREATER_EQUALS"),
    
    LESS("LESS"),
    
    LESS_EQUALS("LESS_EQUALS"),
    
    IN("IN"),
    
    BETWEEN("BETWEEN"),
    
    EMPTY("EMPTY"),
    
    NOT_EMPTY("NOT_EMPTY");

    private final String value;

    OperationEnum(String value) {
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
    public static OperationEnum fromValue(String value) {
      for (OperationEnum b : OperationEnum.values()) {
        if (b.value.equals(value)) {
          return b;
        }
      }
      throw new IllegalArgumentException("Unexpected value '" + value + "'");
    }
  }

  private OperationEnum operation;

  private JsonNullable<Object> value = JsonNullable.<Object>undefined();

  public AppTableConditionModel() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public AppTableConditionModel(String column, OperationEnum operation) {
    this.column = column;
    this.operation = operation;
  }

  public AppTableConditionModel column(String column) {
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

  public AppTableConditionModel operation(OperationEnum operation) {
    this.operation = operation;
    return this;
  }

  /**
   * Get operation
   * @return operation
   */
  @NotNull 
  @Schema(name = "operation", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("operation")
  public OperationEnum getOperation() {
    return operation;
  }

  @JsonProperty("operation")
  public void setOperation(OperationEnum operation) {
    this.operation = operation;
  }

  public AppTableConditionModel value(Object value) {
    this.value = JsonNullable.of(value);
    return this;
  }

  /**
   * A single value; a list for IN, a list of two for BETWEEN, nothing for EMPTY and NOT_EMPTY.
   * @return value
   */
  
  @Schema(name = "value", description = "A single value; a list for IN, a list of two for BETWEEN, nothing for EMPTY and NOT_EMPTY.", requiredMode = Schema.RequiredMode.NOT_REQUIRED, nullable = true)
  @JsonProperty("value")
  public JsonNullable<Object> getValue() {
    return value;
  }

  public void setValue(JsonNullable<Object> value) {
    this.value = value;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    AppTableConditionModel appTableCondition = (AppTableConditionModel) o;
    return Objects.equals(this.column, appTableCondition.column) &&
        Objects.equals(this.operation, appTableCondition.operation) &&
        equalsNullable(this.value, appTableCondition.value);
  }

  private static <T> boolean equalsNullable(JsonNullable<T> a, JsonNullable<T> b) {
    return a == b || (a != null && b != null && a.isPresent() && b.isPresent() && Objects.deepEquals(a.get(), b.get()));
  }

  @Override
  public int hashCode() {
    return Objects.hash(column, operation, hashCodeNullable(value));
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
    sb.append("class AppTableConditionModel {\n");
    sb.append("    column: ").append(toIndentedString(column)).append("\n");
    sb.append("    operation: ").append(toIndentedString(operation)).append("\n");
    sb.append("    value: ").append(toIndentedString(value)).append("\n");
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

