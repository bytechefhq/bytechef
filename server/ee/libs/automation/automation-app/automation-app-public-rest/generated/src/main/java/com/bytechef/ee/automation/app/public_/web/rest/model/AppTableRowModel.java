package com.bytechef.ee.automation.app.public_.web.rest.model;

import java.net.URI;
import java.util.Objects;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonTypeName;
import org.springframework.lang.Nullable;
import org.openapitools.jackson.nullable.JsonNullable;
import java.time.OffsetDateTime;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import io.swagger.v3.oas.annotations.media.Schema;


import java.util.*;
import jakarta.annotation.Generated;

import java.util.Map;
import java.util.HashMap;
import com.fasterxml.jackson.annotation.JsonAnyGetter;
import com.fasterxml.jackson.annotation.JsonAnySetter;
/**
 * A row: its id and the columns the app may read. A date is text, a whole number beyond plus or minus 9007199254740991 and a fraction that JavaScript cannot hold exactly are text, a link is null or an object with id, label and values, and a file is null or an object with id, name, size, type and isPicture.
 */

@Schema(name = "AppTableRow", description = "A row: its id and the columns the app may read. A date is text, a whole number beyond plus or minus 9007199254740991 and a fraction that JavaScript cannot hold exactly are text, a link is null or an object with id, label and values, and a file is null or an object with id, name, size, type and isPicture.")
@JsonTypeName("AppTableRow")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-27T01:56:15.258619+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class AppTableRowModel {

  private JsonNullable<Object> id = JsonNullable.<Object>undefined();

  public AppTableRowModel() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public AppTableRowModel(Object id) {
    this.id = JsonNullable.of(id);
  }

  public AppTableRowModel id(Object id) {
    this.id = JsonNullable.of(id);
    return this;
  }

  /**
   * An integer, or a string when the id is beyond plus or minus 9007199254740991.
   * @return id
   */
  /* @Present */ 
  @Schema(name = "id", description = "An integer, or a string when the id is beyond plus or minus 9007199254740991.", requiredMode = Schema.RequiredMode.REQUIRED, nullable = true)
  @JsonProperty("id")
  public JsonNullable<Object> getId() {
    return id;
  }

  @JsonProperty("id")
  public void setId(JsonNullable<Object> id) {
    this.id = id;
  }
    /**
    * A container for additional, undeclared properties.
    * This is a holder for any undeclared properties as specified with
    * the 'additionalProperties' keyword in the OAS document.
    */
    private Map<String, Object> additionalProperties;

    /**
    * Set the additional (undeclared) property with the specified name and value.
    * If the property does not already exist, create it otherwise replace it.
    */
    @JsonAnySetter
    public AppTableRowModel putAdditionalProperty(String key, Object value) {
        if (this.additionalProperties == null) {
            this.additionalProperties = new HashMap<String, Object>();
        }
        this.additionalProperties.put(key, value);
        return this;
    }

    /**
    * Return the additional (undeclared) property.
    */
    @JsonAnyGetter
    public Map<String, Object> getAdditionalProperties() {
        return additionalProperties;
    }

    /**
    * Return the additional (undeclared) property with the specified name.
    */
    public Object getAdditionalProperty(String key) {
        if (this.additionalProperties == null) {
            return null;
        }
        return this.additionalProperties.get(key);
    }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    AppTableRowModel appTableRow = (AppTableRowModel) o;
    return Objects.equals(this.id, appTableRow.id) &&
    Objects.equals(this.additionalProperties, appTableRow.additionalProperties);
  }

  @Override
  public int hashCode() {
    return Objects.hash(id, additionalProperties);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class AppTableRowModel {\n");
    sb.append("    id: ").append(toIndentedString(id)).append("\n");
    
    sb.append("    additionalProperties: ").append(toIndentedString(additionalProperties)).append("\n");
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

