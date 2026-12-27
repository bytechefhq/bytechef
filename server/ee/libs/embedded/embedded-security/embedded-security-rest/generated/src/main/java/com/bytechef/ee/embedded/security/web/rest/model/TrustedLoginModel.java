package com.bytechef.ee.embedded.security.web.rest.model;

import java.net.URI;
import java.util.Objects;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonTypeName;
import java.time.OffsetDateTime;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.lang.Nullable;
import org.openapitools.jackson.nullable.JsonNullable;
import java.time.OffsetDateTime;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import io.swagger.v3.oas.annotations.media.Schema;


import java.util.*;
import jakarta.annotation.Generated;

/**
 * An outside login whose access tokens are accepted by the embedded MCP servers of an environment.
 */

@Schema(name = "TrustedLogin", description = "An outside login whose access tokens are accepted by the embedded MCP servers of an environment.")
@JsonTypeName("TrustedLogin")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-24T10:50:32.349677+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class TrustedLoginModel {

  private @Nullable String createdBy;

  @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
  private @Nullable OffsetDateTime createdDate;

  private @Nullable Long environmentId;

  private String externalUserIdClaim;

  private @Nullable Long id;

  private String issuerUri;

  private @Nullable String lastModifiedBy;

  @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
  private @Nullable OffsetDateTime lastModifiedDate;

  private String name;

  public TrustedLoginModel() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public TrustedLoginModel(String externalUserIdClaim, String issuerUri, String name) {
    this.externalUserIdClaim = externalUserIdClaim;
    this.issuerUri = issuerUri;
    this.name = name;
  }

  public TrustedLoginModel createdBy(@Nullable String createdBy) {
    this.createdBy = createdBy;
    return this;
  }

  /**
   * The created by.
   * @return createdBy
   */
  
  @Schema(name = "createdBy", accessMode = Schema.AccessMode.READ_ONLY, description = "The created by.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("createdBy")
  public @Nullable String getCreatedBy() {
    return createdBy;
  }

  @JsonProperty("createdBy")
  public void setCreatedBy(@Nullable String createdBy) {
    this.createdBy = createdBy;
  }

  public TrustedLoginModel createdDate(@Nullable OffsetDateTime createdDate) {
    this.createdDate = createdDate;
    return this;
  }

  /**
   * The created date.
   * @return createdDate
   */
  @Valid 
  @Schema(name = "createdDate", accessMode = Schema.AccessMode.READ_ONLY, description = "The created date.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("createdDate")
  public @Nullable OffsetDateTime getCreatedDate() {
    return createdDate;
  }

  @JsonProperty("createdDate")
  public void setCreatedDate(@Nullable OffsetDateTime createdDate) {
    this.createdDate = createdDate;
  }

  public TrustedLoginModel environmentId(@Nullable Long environmentId) {
    this.environmentId = environmentId;
    return this;
  }

  /**
   * The id of an environment. It can't be changed later.
   * @return environmentId
   */
  
  @Schema(name = "environmentId", description = "The id of an environment. It can't be changed later.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("environmentId")
  public @Nullable Long getEnvironmentId() {
    return environmentId;
  }

  @JsonProperty("environmentId")
  public void setEnvironmentId(@Nullable Long environmentId) {
    this.environmentId = environmentId;
  }

  public TrustedLoginModel externalUserIdClaim(String externalUserIdClaim) {
    this.externalUserIdClaim = externalUserIdClaim;
    return this;
  }

  /**
   * The access token claim that carries the external user id.
   * @return externalUserIdClaim
   */
  @NotNull 
  @Schema(name = "externalUserIdClaim", description = "The access token claim that carries the external user id.", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("externalUserIdClaim")
  public String getExternalUserIdClaim() {
    return externalUserIdClaim;
  }

  @JsonProperty("externalUserIdClaim")
  public void setExternalUserIdClaim(String externalUserIdClaim) {
    this.externalUserIdClaim = externalUserIdClaim;
  }

  public TrustedLoginModel id(@Nullable Long id) {
    this.id = id;
    return this;
  }

  /**
   * The id of a trusted login.
   * @return id
   */
  
  @Schema(name = "id", accessMode = Schema.AccessMode.READ_ONLY, description = "The id of a trusted login.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("id")
  public @Nullable Long getId() {
    return id;
  }

  @JsonProperty("id")
  public void setId(@Nullable Long id) {
    this.id = id;
  }

  public TrustedLoginModel issuerUri(String issuerUri) {
    this.issuerUri = issuerUri;
    return this;
  }

  /**
   * The address of the login, exactly as it stands in the iss claim of its tokens.
   * @return issuerUri
   */
  @NotNull 
  @Schema(name = "issuerUri", description = "The address of the login, exactly as it stands in the iss claim of its tokens.", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("issuerUri")
  public String getIssuerUri() {
    return issuerUri;
  }

  @JsonProperty("issuerUri")
  public void setIssuerUri(String issuerUri) {
    this.issuerUri = issuerUri;
  }

  public TrustedLoginModel lastModifiedBy(@Nullable String lastModifiedBy) {
    this.lastModifiedBy = lastModifiedBy;
    return this;
  }

  /**
   * The last modified by.
   * @return lastModifiedBy
   */
  
  @Schema(name = "lastModifiedBy", accessMode = Schema.AccessMode.READ_ONLY, description = "The last modified by.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("lastModifiedBy")
  public @Nullable String getLastModifiedBy() {
    return lastModifiedBy;
  }

  @JsonProperty("lastModifiedBy")
  public void setLastModifiedBy(@Nullable String lastModifiedBy) {
    this.lastModifiedBy = lastModifiedBy;
  }

  public TrustedLoginModel lastModifiedDate(@Nullable OffsetDateTime lastModifiedDate) {
    this.lastModifiedDate = lastModifiedDate;
    return this;
  }

  /**
   * The last modified date.
   * @return lastModifiedDate
   */
  @Valid 
  @Schema(name = "lastModifiedDate", accessMode = Schema.AccessMode.READ_ONLY, description = "The last modified date.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("lastModifiedDate")
  public @Nullable OffsetDateTime getLastModifiedDate() {
    return lastModifiedDate;
  }

  @JsonProperty("lastModifiedDate")
  public void setLastModifiedDate(@Nullable OffsetDateTime lastModifiedDate) {
    this.lastModifiedDate = lastModifiedDate;
  }

  public TrustedLoginModel name(String name) {
    this.name = name;
    return this;
  }

  /**
   * The name of a trusted login.
   * @return name
   */
  @NotNull 
  @Schema(name = "name", description = "The name of a trusted login.", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("name")
  public String getName() {
    return name;
  }

  @JsonProperty("name")
  public void setName(String name) {
    this.name = name;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    TrustedLoginModel trustedLogin = (TrustedLoginModel) o;
    return Objects.equals(this.createdBy, trustedLogin.createdBy) &&
        Objects.equals(this.createdDate, trustedLogin.createdDate) &&
        Objects.equals(this.environmentId, trustedLogin.environmentId) &&
        Objects.equals(this.externalUserIdClaim, trustedLogin.externalUserIdClaim) &&
        Objects.equals(this.id, trustedLogin.id) &&
        Objects.equals(this.issuerUri, trustedLogin.issuerUri) &&
        Objects.equals(this.lastModifiedBy, trustedLogin.lastModifiedBy) &&
        Objects.equals(this.lastModifiedDate, trustedLogin.lastModifiedDate) &&
        Objects.equals(this.name, trustedLogin.name);
  }

  @Override
  public int hashCode() {
    return Objects.hash(createdBy, createdDate, environmentId, externalUserIdClaim, id, issuerUri, lastModifiedBy, lastModifiedDate, name);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class TrustedLoginModel {\n");
    sb.append("    createdBy: ").append(toIndentedString(createdBy)).append("\n");
    sb.append("    createdDate: ").append(toIndentedString(createdDate)).append("\n");
    sb.append("    environmentId: ").append(toIndentedString(environmentId)).append("\n");
    sb.append("    externalUserIdClaim: ").append(toIndentedString(externalUserIdClaim)).append("\n");
    sb.append("    id: ").append(toIndentedString(id)).append("\n");
    sb.append("    issuerUri: ").append(toIndentedString(issuerUri)).append("\n");
    sb.append("    lastModifiedBy: ").append(toIndentedString(lastModifiedBy)).append("\n");
    sb.append("    lastModifiedDate: ").append(toIndentedString(lastModifiedDate)).append("\n");
    sb.append("    name: ").append(toIndentedString(name)).append("\n");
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

