package com.bytechef.ee.automation.app.public_.web.rest.management.model;

import java.net.URI;
import java.util.Objects;
import com.bytechef.ee.automation.app.public_.web.rest.management.model.AppAgentApprovalModel;
import com.bytechef.ee.automation.app.public_.web.rest.management.model.AppAgentBlockModel;
import com.bytechef.ee.automation.app.public_.web.rest.management.model.AppAgentStateModel;
import com.bytechef.ee.automation.app.public_.web.rest.management.model.AppAgentToolKindModel;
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
 * Something an agent can use.
 */

@Schema(name = "AppAgentTool", description = "Something an agent can use.")
@JsonTypeName("AppAgentTool")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-30T12:21:43.703992+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class AppAgentToolModel {

  private @Nullable AppAgentToolKindModel kind;

  private @Nullable String label;

  private @Nullable String componentName;

  private @Nullable String name;

  private @Nullable AppAgentApprovalModel approval;

  private @Nullable AppAgentBlockModel block;

  private @Nullable String viaAgent;

  private @Nullable AppAgentStateModel state;

  public AppAgentToolModel kind(@Nullable AppAgentToolKindModel kind) {
    this.kind = kind;
    return this;
  }

  /**
   * Get kind
   * @return kind
   */
  @Valid 
  @Schema(name = "kind", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("kind")
  public @Nullable AppAgentToolKindModel getKind() {
    return kind;
  }

  @JsonProperty("kind")
  public void setKind(@Nullable AppAgentToolKindModel kind) {
    this.kind = kind;
  }

  public AppAgentToolModel label(@Nullable String label) {
    this.label = label;
    return this;
  }

  /**
   * Get label
   * @return label
   */
  
  @Schema(name = "label", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("label")
  public @Nullable String getLabel() {
    return label;
  }

  @JsonProperty("label")
  public void setLabel(@Nullable String label) {
    this.label = label;
  }

  public AppAgentToolModel componentName(@Nullable String componentName) {
    this.componentName = componentName;
    return this;
  }

  /**
   * Get componentName
   * @return componentName
   */
  
  @Schema(name = "componentName", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("componentName")
  public @Nullable String getComponentName() {
    return componentName;
  }

  @JsonProperty("componentName")
  public void setComponentName(@Nullable String componentName) {
    this.componentName = componentName;
  }

  public AppAgentToolModel name(@Nullable String name) {
    this.name = name;
    return this;
  }

  /**
   * Get name
   * @return name
   */
  
  @Schema(name = "name", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("name")
  public @Nullable String getName() {
    return name;
  }

  @JsonProperty("name")
  public void setName(@Nullable String name) {
    this.name = name;
  }

  public AppAgentToolModel approval(@Nullable AppAgentApprovalModel approval) {
    this.approval = approval;
    return this;
  }

  /**
   * Get approval
   * @return approval
   */
  @Valid 
  @Schema(name = "approval", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("approval")
  public @Nullable AppAgentApprovalModel getApproval() {
    return approval;
  }

  @JsonProperty("approval")
  public void setApproval(@Nullable AppAgentApprovalModel approval) {
    this.approval = approval;
  }

  public AppAgentToolModel block(@Nullable AppAgentBlockModel block) {
    this.block = block;
    return this;
  }

  /**
   * Get block
   * @return block
   */
  @Valid 
  @Schema(name = "block", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("block")
  public @Nullable AppAgentBlockModel getBlock() {
    return block;
  }

  @JsonProperty("block")
  public void setBlock(@Nullable AppAgentBlockModel block) {
    this.block = block;
  }

  public AppAgentToolModel viaAgent(@Nullable String viaAgent) {
    this.viaAgent = viaAgent;
    return this;
  }

  /**
   * The title of the agent that brings this entry, when it is not the app's own agent.
   * @return viaAgent
   */
  
  @Schema(name = "viaAgent", description = "The title of the agent that brings this entry, when it is not the app's own agent.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("viaAgent")
  public @Nullable String getViaAgent() {
    return viaAgent;
  }

  @JsonProperty("viaAgent")
  public void setViaAgent(@Nullable String viaAgent) {
    this.viaAgent = viaAgent;
  }

  public AppAgentToolModel state(@Nullable AppAgentStateModel state) {
    this.state = state;
    return this;
  }

  /**
   * Get state
   * @return state
   */
  @Valid 
  @Schema(name = "state", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("state")
  public @Nullable AppAgentStateModel getState() {
    return state;
  }

  @JsonProperty("state")
  public void setState(@Nullable AppAgentStateModel state) {
    this.state = state;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    AppAgentToolModel appAgentTool = (AppAgentToolModel) o;
    return Objects.equals(this.kind, appAgentTool.kind) &&
        Objects.equals(this.label, appAgentTool.label) &&
        Objects.equals(this.componentName, appAgentTool.componentName) &&
        Objects.equals(this.name, appAgentTool.name) &&
        Objects.equals(this.approval, appAgentTool.approval) &&
        Objects.equals(this.block, appAgentTool.block) &&
        Objects.equals(this.viaAgent, appAgentTool.viaAgent) &&
        Objects.equals(this.state, appAgentTool.state);
  }

  @Override
  public int hashCode() {
    return Objects.hash(kind, label, componentName, name, approval, block, viaAgent, state);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class AppAgentToolModel {\n");
    sb.append("    kind: ").append(toIndentedString(kind)).append("\n");
    sb.append("    label: ").append(toIndentedString(label)).append("\n");
    sb.append("    componentName: ").append(toIndentedString(componentName)).append("\n");
    sb.append("    name: ").append(toIndentedString(name)).append("\n");
    sb.append("    approval: ").append(toIndentedString(approval)).append("\n");
    sb.append("    block: ").append(toIndentedString(block)).append("\n");
    sb.append("    viaAgent: ").append(toIndentedString(viaAgent)).append("\n");
    sb.append("    state: ").append(toIndentedString(state)).append("\n");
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

