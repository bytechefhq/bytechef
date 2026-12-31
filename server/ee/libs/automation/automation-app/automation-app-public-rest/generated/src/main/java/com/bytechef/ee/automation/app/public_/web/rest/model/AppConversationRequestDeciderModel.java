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
 * Who decides. PERSON is the signed-in person.
 */

@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-31T15:01:29.975170+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public enum AppConversationRequestDeciderModel {
  
  PERSON("PERSON"),
  
  SOMEONE_ELSE("SOMEONE_ELSE"),
  
  SOMEONE_ELSE_ASKED("SOMEONE_ELSE_ASKED"),
  
  ADMINISTRATOR("ADMINISTRATOR");

  private final String value;

  AppConversationRequestDeciderModel(String value) {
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
  public static AppConversationRequestDeciderModel fromValue(String value) {
    for (AppConversationRequestDeciderModel b : AppConversationRequestDeciderModel.values()) {
      if (b.value.equals(value)) {
        return b;
      }
    }
    throw new IllegalArgumentException("Unexpected value '" + value + "'");
  }
}

