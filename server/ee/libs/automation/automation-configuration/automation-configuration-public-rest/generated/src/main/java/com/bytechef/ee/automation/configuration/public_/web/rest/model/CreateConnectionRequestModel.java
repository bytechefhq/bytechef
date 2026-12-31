package com.bytechef.ee.automation.configuration.public_.web.rest.model;

import java.net.URI;
import java.util.Objects;
import com.bytechef.ee.automation.configuration.public_.web.rest.model.ConnectionAuthorizationTypeModel;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonTypeName;
import com.fasterxml.jackson.annotation.JsonValue;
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
 * A request to create a connection.
 */

@Schema(name = "CreateConnectionRequest", description = "A request to create a connection.")
@JsonTypeName("CreateConnectionRequest")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-14T19:07:56.006852+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class CreateConnectionRequestModel {

  private Long workspaceId;

  private String name;

  private String componentName;

  private @Nullable Integer connectionVersion;

  private @Nullable ConnectionAuthorizationTypeModel authorizationType;

  private Map<String, Object> parameters = new HashMap<>();

  public CreateConnectionRequestModel() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public CreateConnectionRequestModel(Long workspaceId, String name, String componentName) {
    this.workspaceId = workspaceId;
    this.name = name;
    this.componentName = componentName;
  }

  public CreateConnectionRequestModel workspaceId(Long workspaceId) {
    this.workspaceId = workspaceId;
    return this;
  }

  /**
   * The id of a workspace. Must be the workspace the API key belongs to.
   * @return workspaceId
   */
  @NotNull 
  @Schema(name = "workspaceId", description = "The id of a workspace. Must be the workspace the API key belongs to.", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("workspaceId")
  public Long getWorkspaceId() {
    return workspaceId;
  }

  @JsonProperty("workspaceId")
  public void setWorkspaceId(Long workspaceId) {
    this.workspaceId = workspaceId;
  }

  public CreateConnectionRequestModel name(String name) {
    this.name = name;
    return this;
  }

  /**
   * The name of a connection.
   * @return name
   */
  @NotNull 
  @Schema(name = "name", description = "The name of a connection.", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("name")
  public String getName() {
    return name;
  }

  @JsonProperty("name")
  public void setName(String name) {
    this.name = name;
  }

  public CreateConnectionRequestModel componentName(String componentName) {
    this.componentName = componentName;
    return this;
  }

  /**
   * The name of the component the connection is for.
   * @return componentName
   */
  @NotNull 
  @Schema(name = "componentName", description = "The name of the component the connection is for.", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("componentName")
  public String getComponentName() {
    return componentName;
  }

  @JsonProperty("componentName")
  public void setComponentName(String componentName) {
    this.componentName = componentName;
  }

  public CreateConnectionRequestModel connectionVersion(@Nullable Integer connectionVersion) {
    this.connectionVersion = connectionVersion;
    return this;
  }

  /**
   * The version of the connection definition. Defaults to the one of the latest component version.
   * @return connectionVersion
   */
  
  @Schema(name = "connectionVersion", description = "The version of the connection definition. Defaults to the one of the latest component version.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("connectionVersion")
  public @Nullable Integer getConnectionVersion() {
    return connectionVersion;
  }

  @JsonProperty("connectionVersion")
  public void setConnectionVersion(@Nullable Integer connectionVersion) {
    this.connectionVersion = connectionVersion;
  }

  public CreateConnectionRequestModel authorizationType(@Nullable ConnectionAuthorizationTypeModel authorizationType) {
    this.authorizationType = authorizationType;
    return this;
  }

  /**
   * Get authorizationType
   * @return authorizationType
   */
  @Valid 
  @Schema(name = "authorizationType", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("authorizationType")
  public @Nullable ConnectionAuthorizationTypeModel getAuthorizationType() {
    return authorizationType;
  }

  @JsonProperty("authorizationType")
  public void setAuthorizationType(@Nullable ConnectionAuthorizationTypeModel authorizationType) {
    this.authorizationType = authorizationType;
  }

  public CreateConnectionRequestModel parameters(Map<String, Object> parameters) {
    this.parameters = parameters;
    return this;
  }

  public CreateConnectionRequestModel putParametersItem(String key, Object parametersItem) {
    if (this.parameters == null) {
      this.parameters = new HashMap<>();
    }
    this.parameters.put(key, parametersItem);
    return this;
  }

  /**
   * The connection parameters, credentials included.
   * @return parameters
   */
  
  @Schema(name = "parameters", description = "The connection parameters, credentials included.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("parameters")
  public Map<String, Object> getParameters() {
    return parameters;
  }

  @JsonProperty("parameters")
  public void setParameters(Map<String, Object> parameters) {
    this.parameters = parameters;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    CreateConnectionRequestModel createConnectionRequest = (CreateConnectionRequestModel) o;
    return Objects.equals(this.workspaceId, createConnectionRequest.workspaceId) &&
        Objects.equals(this.name, createConnectionRequest.name) &&
        Objects.equals(this.componentName, createConnectionRequest.componentName) &&
        Objects.equals(this.connectionVersion, createConnectionRequest.connectionVersion) &&
        Objects.equals(this.authorizationType, createConnectionRequest.authorizationType) &&
        Objects.equals(this.parameters, createConnectionRequest.parameters);
  }

  @Override
  public int hashCode() {
    return Objects.hash(workspaceId, name, componentName, connectionVersion, authorizationType, parameters);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class CreateConnectionRequestModel {\n");
    sb.append("    workspaceId: ").append(toIndentedString(workspaceId)).append("\n");
    sb.append("    name: ").append(toIndentedString(name)).append("\n");
    sb.append("    componentName: ").append(toIndentedString(componentName)).append("\n");
    sb.append("    connectionVersion: ").append(toIndentedString(connectionVersion)).append("\n");
    sb.append("    authorizationType: ").append(toIndentedString(authorizationType)).append("\n");
    sb.append("    parameters: ").append(toIndentedString(parameters)).append("\n");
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

