package com.bytechef.ee.automation.app.public_.web.rest.management.model;

import java.net.URI;
import java.util.Objects;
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
 * An API collection the app calls, with the endpoints it uses.
 */

@Schema(name = "AppApiCollectionNeed", description = "An API collection the app calls, with the endpoints it uses.")
@JsonTypeName("AppApiCollectionNeed")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-22T04:43:41.076771+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class AppApiCollectionNeedModel {

  private String name;

  private List<String> endpoints = new ArrayList<>();

  public AppApiCollectionNeedModel() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public AppApiCollectionNeedModel(String name) {
    this.name = name;
  }

  public AppApiCollectionNeedModel name(String name) {
    this.name = name;
    return this;
  }

  /**
   * Get name
   * @return name
   */
  @NotNull 
  @Schema(name = "name", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("name")
  public String getName() {
    return name;
  }

  @JsonProperty("name")
  public void setName(String name) {
    this.name = name;
  }

  public AppApiCollectionNeedModel endpoints(List<String> endpoints) {
    this.endpoints = endpoints;
    return this;
  }

  public AppApiCollectionNeedModel addEndpointsItem(String endpointsItem) {
    if (this.endpoints == null) {
      this.endpoints = new ArrayList<>();
    }
    this.endpoints.add(endpointsItem);
    return this;
  }

  /**
   * Get endpoints
   * @return endpoints
   */
  
  @Schema(name = "endpoints", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("endpoints")
  public List<String> getEndpoints() {
    return endpoints;
  }

  @JsonProperty("endpoints")
  public void setEndpoints(List<String> endpoints) {
    this.endpoints = endpoints;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    AppApiCollectionNeedModel appApiCollectionNeed = (AppApiCollectionNeedModel) o;
    return Objects.equals(this.name, appApiCollectionNeed.name) &&
        Objects.equals(this.endpoints, appApiCollectionNeed.endpoints);
  }

  @Override
  public int hashCode() {
    return Objects.hash(name, endpoints);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class AppApiCollectionNeedModel {\n");
    sb.append("    name: ").append(toIndentedString(name)).append("\n");
    sb.append("    endpoints: ").append(toIndentedString(endpoints)).append("\n");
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

