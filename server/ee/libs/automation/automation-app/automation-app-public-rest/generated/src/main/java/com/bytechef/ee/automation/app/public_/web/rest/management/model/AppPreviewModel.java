package com.bytechef.ee.automation.app.public_.web.rest.management.model;

import java.net.URI;
import java.util.Objects;
import com.bytechef.ee.automation.app.public_.web.rest.management.model.AppConfirmedNeedsModel;
import com.bytechef.ee.automation.app.public_.web.rest.management.model.AppInstanceModel;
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
 * The preview of an app.
 */

@Schema(name = "AppPreview", description = "The preview of an app.")
@JsonTypeName("AppPreview")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-22T04:43:41.076771+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class AppPreviewModel {

  private @Nullable AppInstanceModel appInstance;

  private @Nullable Long workflowProjectDeploymentId;

  private @Nullable AppConfirmedNeedsModel choices;

  private List<String> missingNeeds = new ArrayList<>();

  public AppPreviewModel appInstance(@Nullable AppInstanceModel appInstance) {
    this.appInstance = appInstance;
    return this;
  }

  /**
   * Get appInstance
   * @return appInstance
   */
  @Valid 
  @Schema(name = "appInstance", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("appInstance")
  public @Nullable AppInstanceModel getAppInstance() {
    return appInstance;
  }

  @JsonProperty("appInstance")
  public void setAppInstance(@Nullable AppInstanceModel appInstance) {
    this.appInstance = appInstance;
  }

  public AppPreviewModel workflowProjectDeploymentId(@Nullable Long workflowProjectDeploymentId) {
    this.workflowProjectDeploymentId = workflowProjectDeploymentId;
    return this;
  }

  /**
   * Get workflowProjectDeploymentId
   * @return workflowProjectDeploymentId
   */
  
  @Schema(name = "workflowProjectDeploymentId", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("workflowProjectDeploymentId")
  public @Nullable Long getWorkflowProjectDeploymentId() {
    return workflowProjectDeploymentId;
  }

  @JsonProperty("workflowProjectDeploymentId")
  public void setWorkflowProjectDeploymentId(@Nullable Long workflowProjectDeploymentId) {
    this.workflowProjectDeploymentId = workflowProjectDeploymentId;
  }

  public AppPreviewModel choices(@Nullable AppConfirmedNeedsModel choices) {
    this.choices = choices;
    return this;
  }

  /**
   * Get choices
   * @return choices
   */
  @Valid 
  @Schema(name = "choices", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("choices")
  public @Nullable AppConfirmedNeedsModel getChoices() {
    return choices;
  }

  @JsonProperty("choices")
  public void setChoices(@Nullable AppConfirmedNeedsModel choices) {
    this.choices = choices;
  }

  public AppPreviewModel missingNeeds(List<String> missingNeeds) {
    this.missingNeeds = missingNeeds;
    return this;
  }

  public AppPreviewModel addMissingNeedsItem(String missingNeedsItem) {
    if (this.missingNeeds == null) {
      this.missingNeeds = new ArrayList<>();
    }
    this.missingNeeds.add(missingNeedsItem);
    return this;
  }

  /**
   * The needs of the draft nothing fills yet.
   * @return missingNeeds
   */
  
  @Schema(name = "missingNeeds", description = "The needs of the draft nothing fills yet.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("missingNeeds")
  public List<String> getMissingNeeds() {
    return missingNeeds;
  }

  @JsonProperty("missingNeeds")
  public void setMissingNeeds(List<String> missingNeeds) {
    this.missingNeeds = missingNeeds;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    AppPreviewModel appPreview = (AppPreviewModel) o;
    return Objects.equals(this.appInstance, appPreview.appInstance) &&
        Objects.equals(this.workflowProjectDeploymentId, appPreview.workflowProjectDeploymentId) &&
        Objects.equals(this.choices, appPreview.choices) &&
        Objects.equals(this.missingNeeds, appPreview.missingNeeds);
  }

  @Override
  public int hashCode() {
    return Objects.hash(appInstance, workflowProjectDeploymentId, choices, missingNeeds);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class AppPreviewModel {\n");
    sb.append("    appInstance: ").append(toIndentedString(appInstance)).append("\n");
    sb.append("    workflowProjectDeploymentId: ").append(toIndentedString(workflowProjectDeploymentId)).append("\n");
    sb.append("    choices: ").append(toIndentedString(choices)).append("\n");
    sb.append("    missingNeeds: ").append(toIndentedString(missingNeeds)).append("\n");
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

