package com.bytechef.ee.automation.app.public_.web.rest.model;

import java.net.URI;
import java.util.Objects;
import com.bytechef.ee.automation.app.public_.web.rest.model.AppConversationRequestDeciderModel;
import com.bytechef.ee.automation.app.public_.web.rest.model.AppConversationRequestKindModel;
import com.bytechef.ee.automation.app.public_.web.rest.model.AppConversationRequestQuestionModel;
import com.bytechef.ee.automation.app.public_.web.rest.model.AppConversationRequestStateModel;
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
 * An approval or a question the answer waits for. Its texts are plain text.
 */

@Schema(name = "AppConversationRequest", description = "An approval or a question the answer waits for. Its texts are plain text.")
@JsonTypeName("AppConversationRequest")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-31T15:01:29.975170+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class AppConversationRequestModel {

  private String id;

  private AppConversationRequestKindModel kind;

  private AppConversationRequestStateModel state;

  private AppConversationRequestDeciderModel decider;

  private JsonNullable<String> title = JsonNullable.<String>undefined();

  private JsonNullable<String> description = JsonNullable.<String>undefined();

  @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
  private JsonNullable<OffsetDateTime> expiresDate = JsonNullable.<OffsetDateTime>undefined();

  private Boolean needsForm;

  private List<@Valid AppConversationRequestQuestionModel> questions = new ArrayList<>();

  private @Nullable String formUrl;

  public AppConversationRequestModel() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public AppConversationRequestModel(String id, AppConversationRequestKindModel kind, AppConversationRequestStateModel state, AppConversationRequestDeciderModel decider, String title, String description, OffsetDateTime expiresDate, Boolean needsForm) {
    this.id = id;
    this.kind = kind;
    this.state = state;
    this.decider = decider;
    this.title = JsonNullable.of(title);
    this.description = JsonNullable.of(description);
    this.expiresDate = JsonNullable.of(expiresDate);
    this.needsForm = needsForm;
  }

  public AppConversationRequestModel id(String id) {
    this.id = id;
    return this;
  }

  /**
   * Get id
   * @return id
   */
  @NotNull 
  @Schema(name = "id", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("id")
  public String getId() {
    return id;
  }

  @JsonProperty("id")
  public void setId(String id) {
    this.id = id;
  }

  public AppConversationRequestModel kind(AppConversationRequestKindModel kind) {
    this.kind = kind;
    return this;
  }

  /**
   * Get kind
   * @return kind
   */
  @NotNull @Valid 
  @Schema(name = "kind", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("kind")
  public AppConversationRequestKindModel getKind() {
    return kind;
  }

  @JsonProperty("kind")
  public void setKind(AppConversationRequestKindModel kind) {
    this.kind = kind;
  }

  public AppConversationRequestModel state(AppConversationRequestStateModel state) {
    this.state = state;
    return this;
  }

  /**
   * Get state
   * @return state
   */
  @NotNull @Valid 
  @Schema(name = "state", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("state")
  public AppConversationRequestStateModel getState() {
    return state;
  }

  @JsonProperty("state")
  public void setState(AppConversationRequestStateModel state) {
    this.state = state;
  }

  public AppConversationRequestModel decider(AppConversationRequestDeciderModel decider) {
    this.decider = decider;
    return this;
  }

  /**
   * Get decider
   * @return decider
   */
  @NotNull @Valid 
  @Schema(name = "decider", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("decider")
  public AppConversationRequestDeciderModel getDecider() {
    return decider;
  }

  @JsonProperty("decider")
  public void setDecider(AppConversationRequestDeciderModel decider) {
    this.decider = decider;
  }

  public AppConversationRequestModel title(String title) {
    this.title = JsonNullable.of(title);
    return this;
  }

  /**
   * Get title
   * @return title
   */
  /* @Present */ 
  @Schema(name = "title", requiredMode = Schema.RequiredMode.REQUIRED, nullable = true)
  @JsonProperty("title")
  public JsonNullable<String> getTitle() {
    return title;
  }

  @JsonProperty("title")
  public void setTitle(JsonNullable<String> title) {
    this.title = title;
  }

  public AppConversationRequestModel description(String description) {
    this.description = JsonNullable.of(description);
    return this;
  }

  /**
   * Get description
   * @return description
   */
  /* @Present */ 
  @Schema(name = "description", requiredMode = Schema.RequiredMode.REQUIRED, nullable = true)
  @JsonProperty("description")
  public JsonNullable<String> getDescription() {
    return description;
  }

  @JsonProperty("description")
  public void setDescription(JsonNullable<String> description) {
    this.description = description;
  }

  public AppConversationRequestModel expiresDate(OffsetDateTime expiresDate) {
    this.expiresDate = JsonNullable.of(expiresDate);
    return this;
  }

  /**
   * Get expiresDate
   * @return expiresDate
   */
  /* @Present */ @Valid 
  @Schema(name = "expiresDate", requiredMode = Schema.RequiredMode.REQUIRED, nullable = true)
  @JsonProperty("expiresDate")
  public JsonNullable<OffsetDateTime> getExpiresDate() {
    return expiresDate;
  }

  @JsonProperty("expiresDate")
  public void setExpiresDate(JsonNullable<OffsetDateTime> expiresDate) {
    this.expiresDate = expiresDate;
  }

  public AppConversationRequestModel needsForm(Boolean needsForm) {
    this.needsForm = needsForm;
    return this;
  }

  /**
   * Whether the request is answered in the form behind formUrl.
   * @return needsForm
   */
  @NotNull 
  @Schema(name = "needsForm", description = "Whether the request is answered in the form behind formUrl.", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("needsForm")
  public Boolean getNeedsForm() {
    return needsForm;
  }

  @JsonProperty("needsForm")
  public void setNeedsForm(Boolean needsForm) {
    this.needsForm = needsForm;
  }

  public AppConversationRequestModel questions(List<@Valid AppConversationRequestQuestionModel> questions) {
    this.questions = questions;
    return this;
  }

  public AppConversationRequestModel addQuestionsItem(AppConversationRequestQuestionModel questionsItem) {
    if (this.questions == null) {
      this.questions = new ArrayList<>();
    }
    this.questions.add(questionsItem);
    return this;
  }

  /**
   * The questions; absent without questions.
   * @return questions
   */
  
  @Schema(name = "questions", description = "The questions; absent without questions.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("questions")
  public List<@Valid AppConversationRequestQuestionModel> getQuestions() {
    return questions;
  }

  @JsonProperty("questions")
  public void setQuestions(List<@Valid AppConversationRequestQuestionModel> questions) {
    this.questions = questions;
  }

  public AppConversationRequestModel formUrl(@Nullable String formUrl) {
    this.formUrl = formUrl;
    return this;
  }

  /**
   * The address of the form; absent when there is none to open.
   * @return formUrl
   */
  
  @Schema(name = "formUrl", description = "The address of the form; absent when there is none to open.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("formUrl")
  public @Nullable String getFormUrl() {
    return formUrl;
  }

  @JsonProperty("formUrl")
  public void setFormUrl(@Nullable String formUrl) {
    this.formUrl = formUrl;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    AppConversationRequestModel appConversationRequest = (AppConversationRequestModel) o;
    return Objects.equals(this.id, appConversationRequest.id) &&
        Objects.equals(this.kind, appConversationRequest.kind) &&
        Objects.equals(this.state, appConversationRequest.state) &&
        Objects.equals(this.decider, appConversationRequest.decider) &&
        Objects.equals(this.title, appConversationRequest.title) &&
        Objects.equals(this.description, appConversationRequest.description) &&
        Objects.equals(this.expiresDate, appConversationRequest.expiresDate) &&
        Objects.equals(this.needsForm, appConversationRequest.needsForm) &&
        Objects.equals(this.questions, appConversationRequest.questions) &&
        Objects.equals(this.formUrl, appConversationRequest.formUrl);
  }

  @Override
  public int hashCode() {
    return Objects.hash(id, kind, state, decider, title, description, expiresDate, needsForm, questions, formUrl);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class AppConversationRequestModel {\n");
    sb.append("    id: ").append(toIndentedString(id)).append("\n");
    sb.append("    kind: ").append(toIndentedString(kind)).append("\n");
    sb.append("    state: ").append(toIndentedString(state)).append("\n");
    sb.append("    decider: ").append(toIndentedString(decider)).append("\n");
    sb.append("    title: ").append(toIndentedString(title)).append("\n");
    sb.append("    description: ").append(toIndentedString(description)).append("\n");
    sb.append("    expiresDate: ").append(toIndentedString(expiresDate)).append("\n");
    sb.append("    needsForm: ").append(toIndentedString(needsForm)).append("\n");
    sb.append("    questions: ").append(toIndentedString(questions)).append("\n");
    sb.append("    formUrl: ").append(toIndentedString(formUrl)).append("\n");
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

