package com.bytechef.ee.automation.app.public_.web.rest.management.model;

import java.net.URI;
import java.util.Objects;
import com.bytechef.ee.automation.app.public_.web.rest.management.model.AppNeedsModel;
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

/**
 * The new needs of an app&#39;s draft.
 */

@Schema(name = "AppNeedsUpdate", description = "The new needs of an app's draft.")
@JsonTypeName("AppNeedsUpdate")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-22T04:43:41.076771+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class AppNeedsUpdateModel {

  private AppNeedsModel needs;

  private @Nullable Boolean accept;

  public AppNeedsUpdateModel() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public AppNeedsUpdateModel(AppNeedsModel needs) {
    this.needs = needs;
  }

  public AppNeedsUpdateModel needs(AppNeedsModel needs) {
    this.needs = needs;
    return this;
  }

  /**
   * Get needs
   * @return needs
   */
  @NotNull @Valid 
  @Schema(name = "needs", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("needs")
  public AppNeedsModel getNeeds() {
    return needs;
  }

  @JsonProperty("needs")
  public void setNeeds(AppNeedsModel needs) {
    this.needs = needs;
  }

  public AppNeedsUpdateModel accept(@Nullable Boolean accept) {
    this.accept = accept;
    return this;
  }

  /**
   * Whether to accept the needs at once. Absent means false.
   * @return accept
   */
  
  @Schema(name = "accept", description = "Whether to accept the needs at once. Absent means false.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("accept")
  public @Nullable Boolean getAccept() {
    return accept;
  }

  @JsonProperty("accept")
  public void setAccept(@Nullable Boolean accept) {
    this.accept = accept;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    AppNeedsUpdateModel appNeedsUpdate = (AppNeedsUpdateModel) o;
    return Objects.equals(this.needs, appNeedsUpdate.needs) &&
        Objects.equals(this.accept, appNeedsUpdate.accept);
  }

  @Override
  public int hashCode() {
    return Objects.hash(needs, accept);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class AppNeedsUpdateModel {\n");
    sb.append("    needs: ").append(toIndentedString(needs)).append("\n");
    sb.append("    accept: ").append(toIndentedString(accept)).append("\n");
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

