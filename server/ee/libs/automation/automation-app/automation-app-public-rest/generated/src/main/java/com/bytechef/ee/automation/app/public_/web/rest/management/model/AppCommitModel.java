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
 * The commit of an app&#39;s draft.
 */

@Schema(name = "AppCommit", description = "The commit of an app's draft.")
@JsonTypeName("AppCommit")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-22T04:43:41.076771+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class AppCommitModel {

  private @Nullable String gitRef;

  private @Nullable String gitCommitSha;

  private @Nullable Boolean needsAccepted;

  public AppCommitModel gitRef(@Nullable String gitRef) {
    this.gitRef = gitRef;
    return this;
  }

  /**
   * Get gitRef
   * @return gitRef
   */
  
  @Schema(name = "gitRef", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("gitRef")
  public @Nullable String getGitRef() {
    return gitRef;
  }

  @JsonProperty("gitRef")
  public void setGitRef(@Nullable String gitRef) {
    this.gitRef = gitRef;
  }

  public AppCommitModel gitCommitSha(@Nullable String gitCommitSha) {
    this.gitCommitSha = gitCommitSha;
    return this;
  }

  /**
   * Get gitCommitSha
   * @return gitCommitSha
   */
  
  @Schema(name = "gitCommitSha", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("gitCommitSha")
  public @Nullable String getGitCommitSha() {
    return gitCommitSha;
  }

  @JsonProperty("gitCommitSha")
  public void setGitCommitSha(@Nullable String gitCommitSha) {
    this.gitCommitSha = gitCommitSha;
  }

  public AppCommitModel needsAccepted(@Nullable Boolean needsAccepted) {
    this.needsAccepted = needsAccepted;
    return this;
  }

  /**
   * Get needsAccepted
   * @return needsAccepted
   */
  
  @Schema(name = "needsAccepted", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("needsAccepted")
  public @Nullable Boolean getNeedsAccepted() {
    return needsAccepted;
  }

  @JsonProperty("needsAccepted")
  public void setNeedsAccepted(@Nullable Boolean needsAccepted) {
    this.needsAccepted = needsAccepted;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    AppCommitModel appCommit = (AppCommitModel) o;
    return Objects.equals(this.gitRef, appCommit.gitRef) &&
        Objects.equals(this.gitCommitSha, appCommit.gitCommitSha) &&
        Objects.equals(this.needsAccepted, appCommit.needsAccepted);
  }

  @Override
  public int hashCode() {
    return Objects.hash(gitRef, gitCommitSha, needsAccepted);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class AppCommitModel {\n");
    sb.append("    gitRef: ").append(toIndentedString(gitRef)).append("\n");
    sb.append("    gitCommitSha: ").append(toIndentedString(gitCommitSha)).append("\n");
    sb.append("    needsAccepted: ").append(toIndentedString(needsAccepted)).append("\n");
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

