package com.bytechef.ee.automation.app.public_.web.rest.model;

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
 * AppTableRowValuesModel
 */

@JsonTypeName("AppTableRowValues")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-27T01:56:15.258619+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class AppTableRowValuesModel {

  private Map<String, Object> values = new HashMap<>();

  public AppTableRowValuesModel() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public AppTableRowValuesModel(Map<String, Object> values) {
    this.values = values;
  }

  public AppTableRowValuesModel values(Map<String, Object> values) {
    this.values = values;
    return this;
  }

  public AppTableRowValuesModel putValuesItem(String key, Object valuesItem) {
    if (this.values == null) {
      this.values = new HashMap<>();
    }
    this.values.put(key, valuesItem);
    return this;
  }

  /**
   * The values by writable column. A link takes the id of a row or null. A file takes an object with the uploadId of an upload or null.
   * @return values
   */
  @NotNull 
  @Schema(name = "values", description = "The values by writable column. A link takes the id of a row or null. A file takes an object with the uploadId of an upload or null.", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("values")
  public Map<String, Object> getValues() {
    return values;
  }

  @JsonProperty("values")
  public void setValues(Map<String, Object> values) {
    this.values = values;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    AppTableRowValuesModel appTableRowValues = (AppTableRowValuesModel) o;
    return Objects.equals(this.values, appTableRowValues.values);
  }

  @Override
  public int hashCode() {
    return Objects.hash(values);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class AppTableRowValuesModel {\n");
    sb.append("    values: ").append(toIndentedString(values)).append("\n");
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

