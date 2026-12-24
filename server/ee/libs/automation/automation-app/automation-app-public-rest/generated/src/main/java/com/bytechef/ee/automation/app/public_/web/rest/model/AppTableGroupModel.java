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
 * AppTableGroupModel
 */

@JsonTypeName("AppTableGroup")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-24T23:38:12.636904+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class AppTableGroupModel {

  private Map<String, Object> keys = new HashMap<>();

  private Map<String, Object> values = new HashMap<>();

  public AppTableGroupModel() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public AppTableGroupModel(Map<String, Object> keys, Map<String, Object> values) {
    this.keys = keys;
    this.values = values;
  }

  public AppTableGroupModel keys(Map<String, Object> keys) {
    this.keys = keys;
    return this;
  }

  public AppTableGroupModel putKeysItem(String key, Object keysItem) {
    if (this.keys == null) {
      this.keys = new HashMap<>();
    }
    this.keys.put(key, keysItem);
    return this;
  }

  /**
   * The value per group column; for a link an object with id and label.
   * @return keys
   */
  @NotNull 
  @Schema(name = "keys", description = "The value per group column; for a link an object with id and label.", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("keys")
  public Map<String, Object> getKeys() {
    return keys;
  }

  @JsonProperty("keys")
  public void setKeys(Map<String, Object> keys) {
    this.keys = keys;
  }

  public AppTableGroupModel values(Map<String, Object> values) {
    this.values = values;
    return this;
  }

  public AppTableGroupModel putValuesItem(String key, Object valuesItem) {
    if (this.values == null) {
      this.values = new HashMap<>();
    }
    this.values.put(key, valuesItem);
    return this;
  }

  /**
   * The result per measure.
   * @return values
   */
  @NotNull 
  @Schema(name = "values", description = "The result per measure.", requiredMode = Schema.RequiredMode.REQUIRED)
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
    AppTableGroupModel appTableGroup = (AppTableGroupModel) o;
    return Objects.equals(this.keys, appTableGroup.keys) &&
        Objects.equals(this.values, appTableGroup.values);
  }

  @Override
  public int hashCode() {
    return Objects.hash(keys, values);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class AppTableGroupModel {\n");
    sb.append("    keys: ").append(toIndentedString(keys)).append("\n");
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

