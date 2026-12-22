package com.bytechef.ee.automation.app.public_.web.rest.management.model;

import java.net.URI;
import java.util.Objects;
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
 * The values to record a release with.
 */

@Schema(name = "AppReleaseRecordInput", description = "The values to record a release with.")
@JsonTypeName("AppReleaseRecordInput")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-22T11:13:50.670168+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class AppReleaseRecordInputModel {

  private String gitCommitSha;

  private @Nullable String url;

  public AppReleaseRecordInputModel() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public AppReleaseRecordInputModel(String gitCommitSha) {
    this.gitCommitSha = gitCommitSha;
  }

  public AppReleaseRecordInputModel gitCommitSha(String gitCommitSha) {
    this.gitCommitSha = gitCommitSha;
    return this;
  }

  /**
   * The commit that went online, the full hash of 40 or 64 hexadecimal characters.
   * @return gitCommitSha
   */
  @NotNull @Size(max = 64) 
  @Schema(name = "gitCommitSha", description = "The commit that went online, the full hash of 40 or 64 hexadecimal characters.", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("gitCommitSha")
  public String getGitCommitSha() {
    return gitCommitSha;
  }

  @JsonProperty("gitCommitSha")
  public void setGitCommitSha(String gitCommitSha) {
    this.gitCommitSha = gitCommitSha;
  }

  public AppReleaseRecordInputModel url(@Nullable String url) {
    this.url = url;
    return this;
  }

  /**
   * Where the app is served, an absolute http or https URL.
   * @return url
   */
  @Size(max = 2048) 
  @Schema(name = "url", description = "Where the app is served, an absolute http or https URL.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("url")
  public @Nullable String getUrl() {
    return url;
  }

  @JsonProperty("url")
  public void setUrl(@Nullable String url) {
    this.url = url;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    AppReleaseRecordInputModel appReleaseRecordInput = (AppReleaseRecordInputModel) o;
    return Objects.equals(this.gitCommitSha, appReleaseRecordInput.gitCommitSha) &&
        Objects.equals(this.url, appReleaseRecordInput.url);
  }

  @Override
  public int hashCode() {
    return Objects.hash(gitCommitSha, url);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class AppReleaseRecordInputModel {\n");
    sb.append("    gitCommitSha: ").append(toIndentedString(gitCommitSha)).append("\n");
    sb.append("    url: ").append(toIndentedString(url)).append("\n");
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

