/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.embedded.configuration.tool.model;

import com.bytechef.ee.embedded.configuration.dto.AutomationProjectDTO;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public record EmbeddedAutomationInfo(
    @JsonProperty("id") @JsonPropertyDescription("The unique identifier of the Embedded automation, used as projectId by the Embedded automation workflow tools") long id,
    @JsonProperty("name") @JsonPropertyDescription("The name of the Embedded automation") String name,
    @JsonProperty("description") @JsonPropertyDescription("The description of the Embedded automation") @Nullable String description,
    @JsonProperty("published") @JsonPropertyDescription("Whether a version has been published to connected users") boolean published,
    @JsonProperty("last_published_version") @JsonPropertyDescription("The last published version, if any") @Nullable Integer lastPublishedVersion,
    @JsonProperty("last_published_date") @JsonPropertyDescription("When the last version was published, if ever") @Nullable Instant lastPublishedDate,
    @JsonProperty("unpublished_changes") @JsonPropertyDescription("Whether the draft has changes since the last published version; true when no version has been published") boolean unpublishedChanges,
    @JsonProperty("configuration_count") @JsonPropertyDescription("How many configurations, across all environments, release this automation to connected users") int configurationCount) {

    public static EmbeddedAutomationInfo of(AutomationProjectDTO automationProjectDTO) {
        return new EmbeddedAutomationInfo(
            automationProjectDTO.id(), automationProjectDTO.name(), automationProjectDTO.description(),
            automationProjectDTO.published(), automationProjectDTO.lastPublishedVersion(),
            automationProjectDTO.lastPublishedDate(), automationProjectDTO.unpublishedChanges(),
            automationProjectDTO.configurationCount());
    }
}
