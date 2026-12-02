package com.bytechef.ee.automation.configuration.public_.web.rest.model;

import java.net.URI;
import java.util.Objects;
import com.bytechef.ee.automation.configuration.public_.web.rest.model.WorkflowConnectionModel;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonTypeName;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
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
 * A workflow of a project deployment.
 */

@Schema(name = "ProjectDeploymentWorkflow", description = "A workflow of a project deployment.")
@JsonTypeName("ProjectDeploymentWorkflow")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-14T19:07:56.006852+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class ProjectDeploymentWorkflowModel {

  private String workflowId;

  private @Nullable String workflowUuid;

  private @Nullable Boolean enabled;

  private Map<String, Object> inputs = new HashMap<>();

  private List<@Valid WorkflowConnectionModel> connections = new ArrayList<>();

  private @Nullable String webhookUrl;

  public ProjectDeploymentWorkflowModel() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public ProjectDeploymentWorkflowModel(String workflowId) {
    this.workflowId = workflowId;
  }

  public ProjectDeploymentWorkflowModel workflowId(String workflowId) {
    this.workflowId = workflowId;
    return this;
  }

  /**
   * The id of the deployed workflow.
   * @return workflowId
   */
  @NotNull 
  @Schema(name = "workflowId", description = "The id of the deployed workflow.", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("workflowId")
  public String getWorkflowId() {
    return workflowId;
  }

  @JsonProperty("workflowId")
  public void setWorkflowId(String workflowId) {
    this.workflowId = workflowId;
  }

  public ProjectDeploymentWorkflowModel workflowUuid(@Nullable String workflowUuid) {
    this.workflowUuid = workflowUuid;
    return this;
  }

  /**
   * The uuid of a workflow, which stays the same in every project version.
   * @return workflowUuid
   */
  
  @Schema(name = "workflowUuid", description = "The uuid of a workflow, which stays the same in every project version.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("workflowUuid")
  public @Nullable String getWorkflowUuid() {
    return workflowUuid;
  }

  @JsonProperty("workflowUuid")
  public void setWorkflowUuid(@Nullable String workflowUuid) {
    this.workflowUuid = workflowUuid;
  }

  public ProjectDeploymentWorkflowModel enabled(@Nullable Boolean enabled) {
    this.enabled = enabled;
    return this;
  }

  /**
   * Whether the workflow is enabled in the deployment.
   * @return enabled
   */
  
  @Schema(name = "enabled", description = "Whether the workflow is enabled in the deployment.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("enabled")
  public @Nullable Boolean getEnabled() {
    return enabled;
  }

  @JsonProperty("enabled")
  public void setEnabled(@Nullable Boolean enabled) {
    this.enabled = enabled;
  }

  public ProjectDeploymentWorkflowModel inputs(Map<String, Object> inputs) {
    this.inputs = inputs;
    return this;
  }

  public ProjectDeploymentWorkflowModel putInputsItem(String key, Object inputsItem) {
    if (this.inputs == null) {
      this.inputs = new HashMap<>();
    }
    this.inputs.put(key, inputsItem);
    return this;
  }

  /**
   * The workflow inputs.
   * @return inputs
   */
  
  @Schema(name = "inputs", description = "The workflow inputs.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("inputs")
  public Map<String, Object> getInputs() {
    return inputs;
  }

  @JsonProperty("inputs")
  public void setInputs(Map<String, Object> inputs) {
    this.inputs = inputs;
  }

  public ProjectDeploymentWorkflowModel connections(List<@Valid WorkflowConnectionModel> connections) {
    this.connections = connections;
    return this;
  }

  public ProjectDeploymentWorkflowModel addConnectionsItem(WorkflowConnectionModel connectionsItem) {
    if (this.connections == null) {
      this.connections = new ArrayList<>();
    }
    this.connections.add(connectionsItem);
    return this;
  }

  /**
   * The connections of the workflow nodes.
   * @return connections
   */
  
  @Schema(name = "connections", description = "The connections of the workflow nodes.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("connections")
  public List<@Valid WorkflowConnectionModel> getConnections() {
    return connections;
  }

  @JsonProperty("connections")
  public void setConnections(List<@Valid WorkflowConnectionModel> connections) {
    this.connections = connections;
  }

  public ProjectDeploymentWorkflowModel webhookUrl(@Nullable String webhookUrl) {
    this.webhookUrl = webhookUrl;
    return this;
  }

  /**
   * The URL that starts the workflow, when it has a static webhook trigger.
   * @return webhookUrl
   */
  
  @Schema(name = "webhookUrl", description = "The URL that starts the workflow, when it has a static webhook trigger.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("webhookUrl")
  public @Nullable String getWebhookUrl() {
    return webhookUrl;
  }

  @JsonProperty("webhookUrl")
  public void setWebhookUrl(@Nullable String webhookUrl) {
    this.webhookUrl = webhookUrl;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    ProjectDeploymentWorkflowModel projectDeploymentWorkflow = (ProjectDeploymentWorkflowModel) o;
    return Objects.equals(this.workflowId, projectDeploymentWorkflow.workflowId) &&
        Objects.equals(this.workflowUuid, projectDeploymentWorkflow.workflowUuid) &&
        Objects.equals(this.enabled, projectDeploymentWorkflow.enabled) &&
        Objects.equals(this.inputs, projectDeploymentWorkflow.inputs) &&
        Objects.equals(this.connections, projectDeploymentWorkflow.connections) &&
        Objects.equals(this.webhookUrl, projectDeploymentWorkflow.webhookUrl);
  }

  @Override
  public int hashCode() {
    return Objects.hash(workflowId, workflowUuid, enabled, inputs, connections, webhookUrl);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class ProjectDeploymentWorkflowModel {\n");
    sb.append("    workflowId: ").append(toIndentedString(workflowId)).append("\n");
    sb.append("    workflowUuid: ").append(toIndentedString(workflowUuid)).append("\n");
    sb.append("    enabled: ").append(toIndentedString(enabled)).append("\n");
    sb.append("    inputs: ").append(toIndentedString(inputs)).append("\n");
    sb.append("    connections: ").append(toIndentedString(connections)).append("\n");
    sb.append("    webhookUrl: ").append(toIndentedString(webhookUrl)).append("\n");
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

