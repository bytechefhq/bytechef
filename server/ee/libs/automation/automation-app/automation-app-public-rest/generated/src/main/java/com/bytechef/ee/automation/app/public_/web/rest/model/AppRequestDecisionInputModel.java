package com.bytechef.ee.automation.app.public_.web.rest.model;

import java.net.URI;
import java.util.Objects;
import com.bytechef.ee.automation.app.public_.web.rest.model.AppRequestAnswerInputModel;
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
 * Either approved or answers, never both.
 */

@Schema(name = "AppRequestDecisionInput", description = "Either approved or answers, never both.")
@JsonTypeName("AppRequestDecisionInput")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-31T15:01:29.975170+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class AppRequestDecisionInputModel {

  private @Nullable Boolean approved;

  private List<@Valid AppRequestAnswerInputModel> answers = new ArrayList<>();

  public AppRequestDecisionInputModel approved(@Nullable Boolean approved) {
    this.approved = approved;
    return this;
  }

  /**
   * Whether an approval is given.
   * @return approved
   */
  
  @Schema(name = "approved", description = "Whether an approval is given.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("approved")
  public @Nullable Boolean getApproved() {
    return approved;
  }

  @JsonProperty("approved")
  public void setApproved(@Nullable Boolean approved) {
    this.approved = approved;
  }

  public AppRequestDecisionInputModel answers(List<@Valid AppRequestAnswerInputModel> answers) {
    this.answers = answers;
    return this;
  }

  public AppRequestDecisionInputModel addAnswersItem(AppRequestAnswerInputModel answersItem) {
    if (this.answers == null) {
      this.answers = new ArrayList<>();
    }
    this.answers.add(answersItem);
    return this;
  }

  /**
   * One answer for each question, in the order of the questions.
   * @return answers
   */
  
  @Schema(name = "answers", description = "One answer for each question, in the order of the questions.", requiredMode = Schema.RequiredMode.NOT_REQUIRED)
  @JsonProperty("answers")
  public List<@Valid AppRequestAnswerInputModel> getAnswers() {
    return answers;
  }

  @JsonProperty("answers")
  public void setAnswers(List<@Valid AppRequestAnswerInputModel> answers) {
    this.answers = answers;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    AppRequestDecisionInputModel appRequestDecisionInput = (AppRequestDecisionInputModel) o;
    return Objects.equals(this.approved, appRequestDecisionInput.approved) &&
        Objects.equals(this.answers, appRequestDecisionInput.answers);
  }

  @Override
  public int hashCode() {
    return Objects.hash(approved, answers);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class AppRequestDecisionInputModel {\n");
    sb.append("    approved: ").append(toIndentedString(approved)).append("\n");
    sb.append("    answers: ").append(toIndentedString(answers)).append("\n");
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

