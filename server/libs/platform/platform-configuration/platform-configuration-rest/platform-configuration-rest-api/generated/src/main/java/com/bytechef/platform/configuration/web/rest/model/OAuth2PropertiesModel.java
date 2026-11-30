package com.bytechef.platform.configuration.web.rest.model;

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
 * OAuth2PropertiesModel
 */

@JsonTypeName("OAuth2Properties")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-11-30T00:54:25.411336+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class OAuth2PropertiesModel {

  private @Nullable String clientIdMetadataDocumentUrl;

  private @Nullable String redirectUri;

  private List<String> predefinedApps = new ArrayList<>();

  public OAuth2PropertiesModel clientIdMetadataDocumentUrl(@Nullable String clientIdMetadataDocumentUrl) {
    this.clientIdMetadataDocumentUrl = clientIdMetadataDocumentUrl;
    return this;
  }

  /**
   * The client id MCP Client connections sign in with on authorization servers that support client ID metadata documents and have no registration endpoint, or null when this instance cannot use one.
   * @return clientIdMetadataDocumentUrl
   */
  
  @Schema(name = "clientIdMetadataDocumentUrl", accessMode = Schema.AccessMode.READ_ONLY, description = "The client id MCP Client connections sign in with on authorization servers that support client ID metadata documents and have no registration endpoint, or null when this instance cannot use one.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("clientIdMetadataDocumentUrl")
  public @Nullable String getClientIdMetadataDocumentUrl() {
    return clientIdMetadataDocumentUrl;
  }

  @JsonProperty("clientIdMetadataDocumentUrl")
  public void setClientIdMetadataDocumentUrl(@Nullable String clientIdMetadataDocumentUrl) {
    this.clientIdMetadataDocumentUrl = clientIdMetadataDocumentUrl;
  }

  public OAuth2PropertiesModel redirectUri(@Nullable String redirectUri) {
    this.redirectUri = redirectUri;
    return this;
  }

  /**
   * The redirect URI used for OAuth2 callback URL.
   * @return redirectUri
   */
  
  @Schema(name = "redirectUri", accessMode = Schema.AccessMode.READ_ONLY, description = "The redirect URI used for OAuth2 callback URL.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("redirectUri")
  public @Nullable String getRedirectUri() {
    return redirectUri;
  }

  @JsonProperty("redirectUri")
  public void setRedirectUri(@Nullable String redirectUri) {
    this.redirectUri = redirectUri;
  }

  public OAuth2PropertiesModel predefinedApps(List<String> predefinedApps) {
    this.predefinedApps = predefinedApps;
    return this;
  }

  public OAuth2PropertiesModel addPredefinedAppsItem(String predefinedAppsItem) {
    if (this.predefinedApps == null) {
      this.predefinedApps = new ArrayList<>();
    }
    this.predefinedApps.add(predefinedAppsItem);
    return this;
  }

  /**
   * The list of predefined OAuth2 apps.
   * @return predefinedApps
   */
  
  @Schema(name = "predefinedApps", accessMode = Schema.AccessMode.READ_ONLY, description = "The list of predefined OAuth2 apps.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("predefinedApps")
  public List<String> getPredefinedApps() {
    return predefinedApps;
  }

  @JsonProperty("predefinedApps")
  public void setPredefinedApps(List<String> predefinedApps) {
    this.predefinedApps = predefinedApps;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    OAuth2PropertiesModel oauth2Properties = (OAuth2PropertiesModel) o;
    return Objects.equals(this.clientIdMetadataDocumentUrl, oauth2Properties.clientIdMetadataDocumentUrl) &&
        Objects.equals(this.redirectUri, oauth2Properties.redirectUri) &&
        Objects.equals(this.predefinedApps, oauth2Properties.predefinedApps);
  }

  @Override
  public int hashCode() {
    return Objects.hash(clientIdMetadataDocumentUrl, redirectUri, predefinedApps);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class OAuth2PropertiesModel {\n");
    sb.append("    clientIdMetadataDocumentUrl: ").append(toIndentedString(clientIdMetadataDocumentUrl)).append("\n");
    sb.append("    redirectUri: ").append(toIndentedString(redirectUri)).append("\n");
    sb.append("    predefinedApps: ").append(toIndentedString(predefinedApps)).append("\n");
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

