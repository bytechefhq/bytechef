package com.bytechef.ee.automation.app.public_.web.rest.management.model;

import java.net.URI;
import java.util.Objects;
import com.bytechef.ee.automation.app.public_.web.rest.management.model.AppCategoryModel;
import com.bytechef.ee.automation.app.public_.web.rest.management.model.AppKindModel;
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
 * The values to create an app with. The kind cannot be changed afterwards.
 */

@Schema(name = "AppInput", description = "The values to create an app with. The kind cannot be changed afterwards.")
@JsonTypeName("AppInput")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-22T04:43:41.076771+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class AppInputModel {

  private String name;

  private @Nullable String description;

  private AppKindModel kind;

  private @Nullable AppCategoryModel category;

  private @Nullable Boolean portalDiscoverable;

  public AppInputModel() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public AppInputModel(String name, AppKindModel kind) {
    this.name = name;
    this.kind = kind;
  }

  public AppInputModel name(String name) {
    this.name = name;
    return this;
  }

  /**
   * Get name
   * @return name
   */
  @NotNull @Size(max = 256) 
  @Schema(name = "name", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("name")
  public String getName() {
    return name;
  }

  @JsonProperty("name")
  public void setName(String name) {
    this.name = name;
  }

  public AppInputModel description(@Nullable String description) {
    this.description = description;
    return this;
  }

  /**
   * Get description
   * @return description
   */
  
  @Schema(name = "description", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("description")
  public @Nullable String getDescription() {
    return description;
  }

  @JsonProperty("description")
  public void setDescription(@Nullable String description) {
    this.description = description;
  }

  public AppInputModel kind(AppKindModel kind) {
    this.kind = kind;
    return this;
  }

  /**
   * Get kind
   * @return kind
   */
  @NotNull @Valid 
  @Schema(name = "kind", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("kind")
  public AppKindModel getKind() {
    return kind;
  }

  @JsonProperty("kind")
  public void setKind(AppKindModel kind) {
    this.kind = kind;
  }

  public AppInputModel category(@Nullable AppCategoryModel category) {
    this.category = category;
    return this;
  }

  /**
   * Get category
   * @return category
   */
  @Valid 
  @Schema(name = "category", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("category")
  public @Nullable AppCategoryModel getCategory() {
    return category;
  }

  @JsonProperty("category")
  public void setCategory(@Nullable AppCategoryModel category) {
    this.category = category;
  }

  public AppInputModel portalDiscoverable(@Nullable Boolean portalDiscoverable) {
    this.portalDiscoverable = portalDiscoverable;
    return this;
  }

  /**
   * Whether the app is listed in the App Portal while it is ACTIVE. Absent means false.
   * @return portalDiscoverable
   */
  
  @Schema(name = "portalDiscoverable", description = "Whether the app is listed in the App Portal while it is ACTIVE. Absent means false.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("portalDiscoverable")
  public @Nullable Boolean getPortalDiscoverable() {
    return portalDiscoverable;
  }

  @JsonProperty("portalDiscoverable")
  public void setPortalDiscoverable(@Nullable Boolean portalDiscoverable) {
    this.portalDiscoverable = portalDiscoverable;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    AppInputModel appInput = (AppInputModel) o;
    return Objects.equals(this.name, appInput.name) &&
        Objects.equals(this.description, appInput.description) &&
        Objects.equals(this.kind, appInput.kind) &&
        Objects.equals(this.category, appInput.category) &&
        Objects.equals(this.portalDiscoverable, appInput.portalDiscoverable);
  }

  @Override
  public int hashCode() {
    return Objects.hash(name, description, kind, category, portalDiscoverable);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class AppInputModel {\n");
    sb.append("    name: ").append(toIndentedString(name)).append("\n");
    sb.append("    description: ").append(toIndentedString(description)).append("\n");
    sb.append("    kind: ").append(toIndentedString(kind)).append("\n");
    sb.append("    category: ").append(toIndentedString(category)).append("\n");
    sb.append("    portalDiscoverable: ").append(toIndentedString(portalDiscoverable)).append("\n");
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

