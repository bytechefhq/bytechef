package com.bytechef.ee.automation.app.public_.web.rest.management.model;

import java.net.URI;
import java.util.Objects;
import com.bytechef.ee.automation.app.public_.web.rest.management.model.AppNeedChoicesModel;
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
 * What fills the needs of an app&#39;s preview.
 */

@Schema(name = "AppPreviewChoicesUpdate", description = "What fills the needs of an app's preview.")
@JsonTypeName("AppPreviewChoicesUpdate")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-25T12:11:27.824383+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class AppPreviewChoicesUpdateModel {

  private AppNeedChoicesModel choices;

  private @Nullable Long workflowProjectDeploymentId;

  private @Nullable String acceptedNeedsSha256;

  public AppPreviewChoicesUpdateModel() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public AppPreviewChoicesUpdateModel(AppNeedChoicesModel choices) {
    this.choices = choices;
  }

  public AppPreviewChoicesUpdateModel choices(AppNeedChoicesModel choices) {
    this.choices = choices;
    return this;
  }

  /**
   * Get choices
   * @return choices
   */
  @NotNull @Valid 
  @Schema(name = "choices", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("choices")
  public AppNeedChoicesModel getChoices() {
    return choices;
  }

  @JsonProperty("choices")
  public void setChoices(AppNeedChoicesModel choices) {
    this.choices = choices;
  }

  public AppPreviewChoicesUpdateModel workflowProjectDeploymentId(@Nullable Long workflowProjectDeploymentId) {
    this.workflowProjectDeploymentId = workflowProjectDeploymentId;
    return this;
  }

  /**
   * The deployment of the app's own project whose workflows the preview calls. Absent clears it.
   * @return workflowProjectDeploymentId
   */
  
  @Schema(name = "workflowProjectDeploymentId", description = "The deployment of the app's own project whose workflows the preview calls. Absent clears it.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("workflowProjectDeploymentId")
  public @Nullable Long getWorkflowProjectDeploymentId() {
    return workflowProjectDeploymentId;
  }

  @JsonProperty("workflowProjectDeploymentId")
  public void setWorkflowProjectDeploymentId(@Nullable Long workflowProjectDeploymentId) {
    this.workflowProjectDeploymentId = workflowProjectDeploymentId;
  }

  public AppPreviewChoicesUpdateModel acceptedNeedsSha256(@Nullable String acceptedNeedsSha256) {
    this.acceptedNeedsSha256 = acceptedNeedsSha256;
    return this;
  }

  /**
   * The acceptedNeedsSha256 of the draft whose needs the choices were made for. When the accepted needs have another hash by now, nothing is saved and the answer is 409 APP_NEEDS_CHANGED. Absent skips the check.
   * @return acceptedNeedsSha256
   */
  
  @Schema(name = "acceptedNeedsSha256", description = "The acceptedNeedsSha256 of the draft whose needs the choices were made for. When the accepted needs have another hash by now, nothing is saved and the answer is 409 APP_NEEDS_CHANGED. Absent skips the check.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("acceptedNeedsSha256")
  public @Nullable String getAcceptedNeedsSha256() {
    return acceptedNeedsSha256;
  }

  @JsonProperty("acceptedNeedsSha256")
  public void setAcceptedNeedsSha256(@Nullable String acceptedNeedsSha256) {
    this.acceptedNeedsSha256 = acceptedNeedsSha256;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    AppPreviewChoicesUpdateModel appPreviewChoicesUpdate = (AppPreviewChoicesUpdateModel) o;
    return Objects.equals(this.choices, appPreviewChoicesUpdate.choices) &&
        Objects.equals(this.workflowProjectDeploymentId, appPreviewChoicesUpdate.workflowProjectDeploymentId) &&
        Objects.equals(this.acceptedNeedsSha256, appPreviewChoicesUpdate.acceptedNeedsSha256);
  }

  @Override
  public int hashCode() {
    return Objects.hash(choices, workflowProjectDeploymentId, acceptedNeedsSha256);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class AppPreviewChoicesUpdateModel {\n");
    sb.append("    choices: ").append(toIndentedString(choices)).append("\n");
    sb.append("    workflowProjectDeploymentId: ").append(toIndentedString(workflowProjectDeploymentId)).append("\n");
    sb.append("    acceptedNeedsSha256: ").append(toIndentedString(acceptedNeedsSha256)).append("\n");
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

