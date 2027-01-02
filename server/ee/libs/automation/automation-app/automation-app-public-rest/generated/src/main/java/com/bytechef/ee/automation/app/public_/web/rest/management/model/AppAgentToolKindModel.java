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
 * Gets or Sets AppAgentToolKind
 */

@Generated(value = "org.openapitools.codegen.languages.SpringCodegen", date = "2026-12-30T12:21:43.703992+01:00[Europe/Zagreb]", comments = "Generator version: 7.27.0")
public enum AppAgentToolKindModel {
  
  AGENT("AGENT"),
  
  KNOWLEDGE_BASE("KNOWLEDGE_BASE"),
  
  MCP_SERVER("MCP_SERVER"),
  
  SKILL("SKILL"),
  
  TOOL("TOOL");

  private final String value;

  AppAgentToolKindModel(String value) {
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
  public static AppAgentToolKindModel fromValue(String value) {
    for (AppAgentToolKindModel b : AppAgentToolKindModel.values()) {
      if (b.value.equals(value)) {
        return b;
      }
    }
    throw new IllegalArgumentException("Unexpected value '" + value + "'");
  }
}

