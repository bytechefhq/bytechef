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
 * AppTableOptionModel
 */

@JsonTypeName("AppTableOption")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-24T23:38:12.636904+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class AppTableOptionModel {

  private JsonNullable<Object> id = JsonNullable.<Object>undefined();

  private String label;

  private Map<String, Object> values = new HashMap<>();

  public AppTableOptionModel() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public AppTableOptionModel(Object id, String label, Map<String, Object> values) {
    this.id = JsonNullable.of(id);
    this.label = label;
    this.values = values;
  }

  public AppTableOptionModel id(Object id) {
    this.id = JsonNullable.of(id);
    return this;
  }

  /**
   * An integer, or a string when the id is larger than JavaScript can hold exactly.
   * @return id
   */
  /* @Present */ 
  @Schema(name = "id", description = "An integer, or a string when the id is larger than JavaScript can hold exactly.", requiredMode = Schema.RequiredMode.REQUIRED, nullable = true)
  @JsonProperty("id")
  public JsonNullable<Object> getId() {
    return id;
  }

  @JsonProperty("id")
  public void setId(JsonNullable<Object> id) {
    this.id = id;
  }

  public AppTableOptionModel label(String label) {
    this.label = label;
    return this;
  }

  /**
   * Get label
   * @return label
   */
  @NotNull 
  @Schema(name = "label", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("label")
  public String getLabel() {
    return label;
  }

  @JsonProperty("label")
  public void setLabel(String label) {
    this.label = label;
  }

  public AppTableOptionModel values(Map<String, Object> values) {
    this.values = values;
    return this;
  }

  public AppTableOptionModel putValuesItem(String key, Object valuesItem) {
    if (this.values == null) {
      this.values = new HashMap<>();
    }
    this.values.put(key, valuesItem);
    return this;
  }

  /**
   * Get values
   * @return values
   */
  @NotNull 
  @Schema(name = "values", requiredMode = Schema.RequiredMode.REQUIRED)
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
    AppTableOptionModel appTableOption = (AppTableOptionModel) o;
    return Objects.equals(this.id, appTableOption.id) &&
        Objects.equals(this.label, appTableOption.label) &&
        Objects.equals(this.values, appTableOption.values);
  }

  @Override
  public int hashCode() {
    return Objects.hash(id, label, values);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class AppTableOptionModel {\n");
    sb.append("    id: ").append(toIndentedString(id)).append("\n");
    sb.append("    label: ").append(toIndentedString(label)).append("\n");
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

