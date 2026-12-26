package com.bytechef.ee.automation.app.public_.web.rest.management.model;

import java.net.URI;
import java.util.Objects;
import com.bytechef.ee.automation.app.public_.web.rest.management.model.AppConfirmedNeedModel;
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
 * The needs confirmed for an app instance.
 */

@Schema(name = "AppConfirmedNeeds", description = "The needs confirmed for an app instance.")
@JsonTypeName("AppConfirmedNeeds")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-22T04:43:41.076771+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class AppConfirmedNeedsModel {

  private @Nullable Long appInstanceId;

  private List<@Valid AppConfirmedNeedModel> needs = new ArrayList<>();

  public AppConfirmedNeedsModel appInstanceId(@Nullable Long appInstanceId) {
    this.appInstanceId = appInstanceId;
    return this;
  }

  /**
   * Get appInstanceId
   * @return appInstanceId
   */
  
  @Schema(name = "appInstanceId", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("appInstanceId")
  public @Nullable Long getAppInstanceId() {
    return appInstanceId;
  }

  @JsonProperty("appInstanceId")
  public void setAppInstanceId(@Nullable Long appInstanceId) {
    this.appInstanceId = appInstanceId;
  }

  public AppConfirmedNeedsModel needs(List<@Valid AppConfirmedNeedModel> needs) {
    this.needs = needs;
    return this;
  }

  public AppConfirmedNeedsModel addNeedsItem(AppConfirmedNeedModel needsItem) {
    if (this.needs == null) {
      this.needs = new ArrayList<>();
    }
    this.needs.add(needsItem);
    return this;
  }

  /**
   * Get needs
   * @return needs
   */
  
  @Schema(name = "needs", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("needs")
  public List<@Valid AppConfirmedNeedModel> getNeeds() {
    return needs;
  }

  @JsonProperty("needs")
  public void setNeeds(List<@Valid AppConfirmedNeedModel> needs) {
    this.needs = needs;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    AppConfirmedNeedsModel appConfirmedNeeds = (AppConfirmedNeedsModel) o;
    return Objects.equals(this.appInstanceId, appConfirmedNeeds.appInstanceId) &&
        Objects.equals(this.needs, appConfirmedNeeds.needs);
  }

  @Override
  public int hashCode() {
    return Objects.hash(appInstanceId, needs);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class AppConfirmedNeedsModel {\n");
    sb.append("    appInstanceId: ").append(toIndentedString(appInstanceId)).append("\n");
    sb.append("    needs: ").append(toIndentedString(needs)).append("\n");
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

