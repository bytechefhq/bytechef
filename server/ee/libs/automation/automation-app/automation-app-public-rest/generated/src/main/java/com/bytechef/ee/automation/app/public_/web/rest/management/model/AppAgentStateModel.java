package com.bytechef.ee.automation.app.public_.web.rest.management.model;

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
 * HIDDEN means that the caller may not see what the agent can do, UNAVAILABLE that it is deleted, switched off or not published, UNREADABLE that its definition could not be read.
 */

@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-30T14:32:47.119349+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public enum AppAgentStateModel {
  
  AVAILABLE("AVAILABLE"),
  
  HIDDEN("HIDDEN"),
  
  UNAVAILABLE("UNAVAILABLE"),
  
  UNREADABLE("UNREADABLE");

  private final String value;

  AppAgentStateModel(String value) {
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
  public static AppAgentStateModel fromValue(String value) {
    for (AppAgentStateModel b : AppAgentStateModel.values()) {
      if (b.value.equals(value)) {
        return b;
      }
    }
    throw new IllegalArgumentException("Unexpected value '" + value + "'");
  }
}

