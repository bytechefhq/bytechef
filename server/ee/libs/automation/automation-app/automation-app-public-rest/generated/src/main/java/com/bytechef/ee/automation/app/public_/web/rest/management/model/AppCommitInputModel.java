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
 * The Git ref and commit of an app&#39;s draft.
 */

@Schema(name = "AppCommitInput", description = "The Git ref and commit of an app's draft.")
@JsonTypeName("AppCommitInput")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-22T11:13:50.670168+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class AppCommitInputModel {

  private @Nullable String gitRef;

  private String gitCommitSha;

  public AppCommitInputModel() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public AppCommitInputModel(String gitCommitSha) {
    this.gitCommitSha = gitCommitSha;
  }

  public AppCommitInputModel gitRef(@Nullable String gitRef) {
    this.gitRef = gitRef;
    return this;
  }

  /**
   * The branch or tag the commit is on. Absent keeps the stored one, blank clears it.
   * @return gitRef
   */
  @Size(max = 256) 
  @Schema(name = "gitRef", description = "The branch or tag the commit is on. Absent keeps the stored one, blank clears it.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("gitRef")
  public @Nullable String getGitRef() {
    return gitRef;
  }

  @JsonProperty("gitRef")
  public void setGitRef(@Nullable String gitRef) {
    this.gitRef = gitRef;
  }

  public AppCommitInputModel gitCommitSha(String gitCommitSha) {
    this.gitCommitSha = gitCommitSha;
    return this;
  }

  /**
   * The full hash of the commit, 40 or 64 hexadecimal characters.
   * @return gitCommitSha
   */
  @NotNull @Size(max = 64) 
  @Schema(name = "gitCommitSha", description = "The full hash of the commit, 40 or 64 hexadecimal characters.", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("gitCommitSha")
  public String getGitCommitSha() {
    return gitCommitSha;
  }

  @JsonProperty("gitCommitSha")
  public void setGitCommitSha(String gitCommitSha) {
    this.gitCommitSha = gitCommitSha;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    AppCommitInputModel appCommitInput = (AppCommitInputModel) o;
    return Objects.equals(this.gitRef, appCommitInput.gitRef) &&
        Objects.equals(this.gitCommitSha, appCommitInput.gitCommitSha);
  }

  @Override
  public int hashCode() {
    return Objects.hash(gitRef, gitCommitSha);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class AppCommitInputModel {\n");
    sb.append("    gitRef: ").append(toIndentedString(gitRef)).append("\n");
    sb.append("    gitCommitSha: ").append(toIndentedString(gitCommitSha)).append("\n");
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

