package com.bytechef.ee.automation.app.public_.web.rest.management.model;

import java.net.URI;
import java.util.Objects;
import com.bytechef.ee.automation.app.public_.web.rest.management.model.AppKindModel;
import com.bytechef.ee.automation.app.public_.web.rest.management.model.AppNeedsModel;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonTypeName;
import com.fasterxml.jackson.annotation.JsonValue;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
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
 * The draft of an app and what was accepted last.
 */

@Schema(name = "AppDraft", description = "The draft of an app and what was accepted last.")
@JsonTypeName("AppDraft")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-30T12:21:43.703992+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class AppDraftModel {

  private @Nullable Long appId;

  private @Nullable AppKindModel kind;

  private @Nullable Boolean accepted;

  @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
  private @Nullable OffsetDateTime acceptedDate;

  private @Nullable AppNeedsModel needs;

  private @Nullable String needsSha256;

  private @Nullable Boolean needsAccepted;

  private @Nullable AppNeedsModel acceptedNeeds;

  private @Nullable String acceptedNeedsSha256;

  private @Nullable String sourceSha256;

  private @Nullable Boolean sourceAccepted;

  private @Nullable String acceptedSourceSha256;

  private @Nullable String gitRef;

  private @Nullable String gitCommitSha;

  private @Nullable String acceptedGitRef;

  private @Nullable String acceptedGitCommitSha;

  private List<String> keptAgents = new ArrayList<>();

  public AppDraftModel appId(@Nullable Long appId) {
    this.appId = appId;
    return this;
  }

  /**
   * Get appId
   * @return appId
   */
  
  @Schema(name = "appId", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("appId")
  public @Nullable Long getAppId() {
    return appId;
  }

  @JsonProperty("appId")
  public void setAppId(@Nullable Long appId) {
    this.appId = appId;
  }

  public AppDraftModel kind(@Nullable AppKindModel kind) {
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
  public @Nullable AppKindModel getKind() {
    return kind;
  }

  @JsonProperty("kind")
  public void setKind(@Nullable AppKindModel kind) {
    this.kind = kind;
  }

  public AppDraftModel accepted(@Nullable Boolean accepted) {
    this.accepted = accepted;
    return this;
  }

  /**
   * Whether the needs, and for an app run by ByteChef the source, are accepted.
   * @return accepted
   */
  
  @Schema(name = "accepted", description = "Whether the needs, and for an app run by ByteChef the source, are accepted.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("accepted")
  public @Nullable Boolean getAccepted() {
    return accepted;
  }

  @JsonProperty("accepted")
  public void setAccepted(@Nullable Boolean accepted) {
    this.accepted = accepted;
  }

  public AppDraftModel acceptedDate(@Nullable OffsetDateTime acceptedDate) {
    this.acceptedDate = acceptedDate;
    return this;
  }

  /**
   * Get acceptedDate
   * @return acceptedDate
   */
  @Valid 
  @Schema(name = "acceptedDate", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("acceptedDate")
  public @Nullable OffsetDateTime getAcceptedDate() {
    return acceptedDate;
  }

  @JsonProperty("acceptedDate")
  public void setAcceptedDate(@Nullable OffsetDateTime acceptedDate) {
    this.acceptedDate = acceptedDate;
  }

  public AppDraftModel needs(@Nullable AppNeedsModel needs) {
    this.needs = needs;
    return this;
  }

  /**
   * Get needs
   * @return needs
   */
  @Valid 
  @Schema(name = "needs", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("needs")
  public @Nullable AppNeedsModel getNeeds() {
    return needs;
  }

  @JsonProperty("needs")
  public void setNeeds(@Nullable AppNeedsModel needs) {
    this.needs = needs;
  }

  public AppDraftModel needsSha256(@Nullable String needsSha256) {
    this.needsSha256 = needsSha256;
    return this;
  }

  /**
   * Get needsSha256
   * @return needsSha256
   */
  
  @Schema(name = "needsSha256", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("needsSha256")
  public @Nullable String getNeedsSha256() {
    return needsSha256;
  }

  @JsonProperty("needsSha256")
  public void setNeedsSha256(@Nullable String needsSha256) {
    this.needsSha256 = needsSha256;
  }

  public AppDraftModel needsAccepted(@Nullable Boolean needsAccepted) {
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

  public AppDraftModel acceptedNeeds(@Nullable AppNeedsModel acceptedNeeds) {
    this.acceptedNeeds = acceptedNeeds;
    return this;
  }

  /**
   * Get acceptedNeeds
   * @return acceptedNeeds
   */
  @Valid 
  @Schema(name = "acceptedNeeds", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("acceptedNeeds")
  public @Nullable AppNeedsModel getAcceptedNeeds() {
    return acceptedNeeds;
  }

  @JsonProperty("acceptedNeeds")
  public void setAcceptedNeeds(@Nullable AppNeedsModel acceptedNeeds) {
    this.acceptedNeeds = acceptedNeeds;
  }

  public AppDraftModel acceptedNeedsSha256(@Nullable String acceptedNeedsSha256) {
    this.acceptedNeedsSha256 = acceptedNeedsSha256;
    return this;
  }

  /**
   * The hash of the accepted needs, which setAppPreviewChoices takes.
   * @return acceptedNeedsSha256
   */
  
  @Schema(name = "acceptedNeedsSha256", description = "The hash of the accepted needs, which setAppPreviewChoices takes.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("acceptedNeedsSha256")
  public @Nullable String getAcceptedNeedsSha256() {
    return acceptedNeedsSha256;
  }

  @JsonProperty("acceptedNeedsSha256")
  public void setAcceptedNeedsSha256(@Nullable String acceptedNeedsSha256) {
    this.acceptedNeedsSha256 = acceptedNeedsSha256;
  }

  public AppDraftModel sourceSha256(@Nullable String sourceSha256) {
    this.sourceSha256 = sourceSha256;
    return this;
  }

  /**
   * Get sourceSha256
   * @return sourceSha256
   */
  
  @Schema(name = "sourceSha256", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("sourceSha256")
  public @Nullable String getSourceSha256() {
    return sourceSha256;
  }

  @JsonProperty("sourceSha256")
  public void setSourceSha256(@Nullable String sourceSha256) {
    this.sourceSha256 = sourceSha256;
  }

  public AppDraftModel sourceAccepted(@Nullable Boolean sourceAccepted) {
    this.sourceAccepted = sourceAccepted;
    return this;
  }

  /**
   * Get sourceAccepted
   * @return sourceAccepted
   */
  
  @Schema(name = "sourceAccepted", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("sourceAccepted")
  public @Nullable Boolean getSourceAccepted() {
    return sourceAccepted;
  }

  @JsonProperty("sourceAccepted")
  public void setSourceAccepted(@Nullable Boolean sourceAccepted) {
    this.sourceAccepted = sourceAccepted;
  }

  public AppDraftModel acceptedSourceSha256(@Nullable String acceptedSourceSha256) {
    this.acceptedSourceSha256 = acceptedSourceSha256;
    return this;
  }

  /**
   * Get acceptedSourceSha256
   * @return acceptedSourceSha256
   */
  
  @Schema(name = "acceptedSourceSha256", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("acceptedSourceSha256")
  public @Nullable String getAcceptedSourceSha256() {
    return acceptedSourceSha256;
  }

  @JsonProperty("acceptedSourceSha256")
  public void setAcceptedSourceSha256(@Nullable String acceptedSourceSha256) {
    this.acceptedSourceSha256 = acceptedSourceSha256;
  }

  public AppDraftModel gitRef(@Nullable String gitRef) {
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

  public AppDraftModel gitCommitSha(@Nullable String gitCommitSha) {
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

  public AppDraftModel acceptedGitRef(@Nullable String acceptedGitRef) {
    this.acceptedGitRef = acceptedGitRef;
    return this;
  }

  /**
   * Get acceptedGitRef
   * @return acceptedGitRef
   */
  
  @Schema(name = "acceptedGitRef", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("acceptedGitRef")
  public @Nullable String getAcceptedGitRef() {
    return acceptedGitRef;
  }

  @JsonProperty("acceptedGitRef")
  public void setAcceptedGitRef(@Nullable String acceptedGitRef) {
    this.acceptedGitRef = acceptedGitRef;
  }

  public AppDraftModel acceptedGitCommitSha(@Nullable String acceptedGitCommitSha) {
    this.acceptedGitCommitSha = acceptedGitCommitSha;
    return this;
  }

  /**
   * Get acceptedGitCommitSha
   * @return acceptedGitCommitSha
   */
  
  @Schema(name = "acceptedGitCommitSha", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("acceptedGitCommitSha")
  public @Nullable String getAcceptedGitCommitSha() {
    return acceptedGitCommitSha;
  }

  @JsonProperty("acceptedGitCommitSha")
  public void setAcceptedGitCommitSha(@Nullable String acceptedGitCommitSha) {
    this.acceptedGitCommitSha = acceptedGitCommitSha;
  }

  public AppDraftModel keptAgents(List<String> keptAgents) {
    this.keptAgents = keptAgents;
    return this;
  }

  public AppDraftModel addKeptAgentsItem(String keptAgentsItem) {
    if (this.keptAgents == null) {
      this.keptAgents = new ArrayList<>();
    }
    this.keptAgents.add(keptAgentsItem);
    return this;
  }

  /**
   * The keys of the agents the app kept because the needs of the request did not mention agents.
   * @return keptAgents
   */
  
  @Schema(name = "keptAgents", description = "The keys of the agents the app kept because the needs of the request did not mention agents.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("keptAgents")
  public List<String> getKeptAgents() {
    return keptAgents;
  }

  @JsonProperty("keptAgents")
  public void setKeptAgents(List<String> keptAgents) {
    this.keptAgents = keptAgents;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    AppDraftModel appDraft = (AppDraftModel) o;
    return Objects.equals(this.appId, appDraft.appId) &&
        Objects.equals(this.kind, appDraft.kind) &&
        Objects.equals(this.accepted, appDraft.accepted) &&
        Objects.equals(this.acceptedDate, appDraft.acceptedDate) &&
        Objects.equals(this.needs, appDraft.needs) &&
        Objects.equals(this.needsSha256, appDraft.needsSha256) &&
        Objects.equals(this.needsAccepted, appDraft.needsAccepted) &&
        Objects.equals(this.acceptedNeeds, appDraft.acceptedNeeds) &&
        Objects.equals(this.acceptedNeedsSha256, appDraft.acceptedNeedsSha256) &&
        Objects.equals(this.sourceSha256, appDraft.sourceSha256) &&
        Objects.equals(this.sourceAccepted, appDraft.sourceAccepted) &&
        Objects.equals(this.acceptedSourceSha256, appDraft.acceptedSourceSha256) &&
        Objects.equals(this.gitRef, appDraft.gitRef) &&
        Objects.equals(this.gitCommitSha, appDraft.gitCommitSha) &&
        Objects.equals(this.acceptedGitRef, appDraft.acceptedGitRef) &&
        Objects.equals(this.acceptedGitCommitSha, appDraft.acceptedGitCommitSha) &&
        Objects.equals(this.keptAgents, appDraft.keptAgents);
  }

  @Override
  public int hashCode() {
    return Objects.hash(appId, kind, accepted, acceptedDate, needs, needsSha256, needsAccepted, acceptedNeeds, acceptedNeedsSha256, sourceSha256, sourceAccepted, acceptedSourceSha256, gitRef, gitCommitSha, acceptedGitRef, acceptedGitCommitSha, keptAgents);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class AppDraftModel {\n");
    sb.append("    appId: ").append(toIndentedString(appId)).append("\n");
    sb.append("    kind: ").append(toIndentedString(kind)).append("\n");
    sb.append("    accepted: ").append(toIndentedString(accepted)).append("\n");
    sb.append("    acceptedDate: ").append(toIndentedString(acceptedDate)).append("\n");
    sb.append("    needs: ").append(toIndentedString(needs)).append("\n");
    sb.append("    needsSha256: ").append(toIndentedString(needsSha256)).append("\n");
    sb.append("    needsAccepted: ").append(toIndentedString(needsAccepted)).append("\n");
    sb.append("    acceptedNeeds: ").append(toIndentedString(acceptedNeeds)).append("\n");
    sb.append("    acceptedNeedsSha256: ").append(toIndentedString(acceptedNeedsSha256)).append("\n");
    sb.append("    sourceSha256: ").append(toIndentedString(sourceSha256)).append("\n");
    sb.append("    sourceAccepted: ").append(toIndentedString(sourceAccepted)).append("\n");
    sb.append("    acceptedSourceSha256: ").append(toIndentedString(acceptedSourceSha256)).append("\n");
    sb.append("    gitRef: ").append(toIndentedString(gitRef)).append("\n");
    sb.append("    gitCommitSha: ").append(toIndentedString(gitCommitSha)).append("\n");
    sb.append("    acceptedGitRef: ").append(toIndentedString(acceptedGitRef)).append("\n");
    sb.append("    acceptedGitCommitSha: ").append(toIndentedString(acceptedGitCommitSha)).append("\n");
    sb.append("    keptAgents: ").append(toIndentedString(keptAgents)).append("\n");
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

