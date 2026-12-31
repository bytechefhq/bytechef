package com.bytechef.ee.automation.app.public_.web.rest.model;

import java.net.URI;
import java.util.Objects;
import com.fasterxml.jackson.annotation.JsonValue;
import org.openapitools.jackson.nullable.JsonNullable;
import java.time.OffsetDateTime;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import io.swagger.v3.oas.annotations.media.Schema;


import java.util.*;
import jakarta.annotation.Generated;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/**
 * Gets or Sets AppConversationEndReason
 */

@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-31T08:56:25.148764+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public enum AppConversationEndReasonModel {
  
  PERSON("PERSON"),
  
  TIME_LIMIT("TIME_LIMIT"),
  
  APPROVAL("APPROVAL"),
  
  QUESTION("QUESTION"),
  
  TOO_LONG("TOO_LONG"),
  
  PAYMENT_REQUIRED("PAYMENT_REQUIRED"),
  
  EXPIRED("EXPIRED");

  private final String value;

  AppConversationEndReasonModel(String value) {
    this.value = value;
  }

  @JsonValue
  public String getValue() {
    return value;
  }

  @Override
  public String toString() {
    return String.valueOf(value);
  }

  @JsonCreator
  public static AppConversationEndReasonModel fromValue(String value) {
    for (AppConversationEndReasonModel b : AppConversationEndReasonModel.values()) {
      if (b.value.equals(value)) {
        return b;
      }
    }
    throw new IllegalArgumentException("Unexpected value '" + value + "'");
  }
}

