package com.bytechef.ee.automation.app.public_.web.rest.model;

import java.net.URI;
import java.util.Objects;
import com.bytechef.ee.automation.app.public_.web.rest.model.AppConversationRequestOptionModel;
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
 * AppConversationRequestQuestionModel
 */

@JsonTypeName("AppConversationRequestQuestion")
@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-31T15:01:29.975170+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public class AppConversationRequestQuestionModel {

  private JsonNullable<String> header = JsonNullable.<String>undefined();

  private String text;

  private List<@Valid AppConversationRequestOptionModel> options = new ArrayList<>();

  private Boolean multiple;

  public AppConversationRequestQuestionModel() {
    super();
  }

  /**
   * Constructor with only required parameters
   */
  public AppConversationRequestQuestionModel(String header, String text, List<@Valid AppConversationRequestOptionModel> options, Boolean multiple) {
    this.header = JsonNullable.of(header);
    this.text = text;
    this.options = options;
    this.multiple = multiple;
  }

  public AppConversationRequestQuestionModel header(String header) {
    this.header = JsonNullable.of(header);
    return this;
  }

  /**
   * Get header
   * @return header
   */
  /* @Present */ 
  @Schema(name = "header", requiredMode = Schema.RequiredMode.REQUIRED, nullable = true)
  @JsonProperty("header")
  public JsonNullable<String> getHeader() {
    return header;
  }

  @JsonProperty("header")
  public void setHeader(JsonNullable<String> header) {
    this.header = header;
  }

  public AppConversationRequestQuestionModel text(String text) {
    this.text = text;
    return this;
  }

  /**
   * Get text
   * @return text
   */
  @NotNull 
  @Schema(name = "text", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("text")
  public String getText() {
    return text;
  }

  @JsonProperty("text")
  public void setText(String text) {
    this.text = text;
  }

  public AppConversationRequestQuestionModel options(List<@Valid AppConversationRequestOptionModel> options) {
    this.options = options;
    return this;
  }

  public AppConversationRequestQuestionModel addOptionsItem(AppConversationRequestOptionModel optionsItem) {
    if (this.options == null) {
      this.options = new ArrayList<>();
    }
    this.options.add(optionsItem);
    return this;
  }

  /**
   * Get options
   * @return options
   */
  @NotNull 
  @Schema(name = "options", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("options")
  public List<@Valid AppConversationRequestOptionModel> getOptions() {
    return options;
  }

  @JsonProperty("options")
  public void setOptions(List<@Valid AppConversationRequestOptionModel> options) {
    this.options = options;
  }

  public AppConversationRequestQuestionModel multiple(Boolean multiple) {
    this.multiple = multiple;
    return this;
  }

  /**
   * Whether more than one option can be chosen.
   * @return multiple
   */
  @NotNull 
  @Schema(name = "multiple", description = "Whether more than one option can be chosen.", requiredMode = Schema.RequiredMode.REQUIRED)
  @JsonProperty("multiple")
  public Boolean getMultiple() {
    return multiple;
  }

  @JsonProperty("multiple")
  public void setMultiple(Boolean multiple) {
    this.multiple = multiple;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (o == null || getClass() != o.getClass()) {
      return false;
    }
    AppConversationRequestQuestionModel appConversationRequestQuestion = (AppConversationRequestQuestionModel) o;
    return Objects.equals(this.header, appConversationRequestQuestion.header) &&
        Objects.equals(this.text, appConversationRequestQuestion.text) &&
        Objects.equals(this.options, appConversationRequestQuestion.options) &&
        Objects.equals(this.multiple, appConversationRequestQuestion.multiple);
  }

  @Override
  public int hashCode() {
    return Objects.hash(header, text, options, multiple);
  }

  @Override
  public String toString() {
    StringBuilder sb = new StringBuilder();
    sb.append("class AppConversationRequestQuestionModel {\n");
    sb.append("    header: ").append(toIndentedString(header)).append("\n");
    sb.append("    text: ").append(toIndentedString(text)).append("\n");
    sb.append("    options: ").append(toIndentedString(options)).append("\n");
    sb.append("    multiple: ").append(toIndentedString(multiple)).append("\n");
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

