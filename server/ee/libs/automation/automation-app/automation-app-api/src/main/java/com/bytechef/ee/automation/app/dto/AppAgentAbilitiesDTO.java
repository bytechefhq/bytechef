/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.dto;

import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public record AppAgentAbilitiesDTO(
    State state, @Nullable Source source, @Nullable String label, boolean chatMemory, boolean mayAskByItself,
    boolean notesAndSkillChangesOff, boolean rulesRead, List<Tool> tools) {

    public AppAgentAbilitiesDTO {
        tools = List.copyOf(tools);
    }

    public static AppAgentAbilitiesDTO hidden(@Nullable String label) {
        return new AppAgentAbilitiesDTO(State.HIDDEN, null, label, false, false, false, true, List.of());
    }

    public static AppAgentAbilitiesDTO unavailable(@Nullable String label) {
        return new AppAgentAbilitiesDTO(State.UNAVAILABLE, null, label, false, false, false, true, List.of());
    }

    public static AppAgentAbilitiesDTO unreadable(@Nullable String label) {
        return new AppAgentAbilitiesDTO(State.UNREADABLE, null, label, false, false, false, true, List.of());
    }

    public enum Approval {
        NONE, MAY_ASK, ASKS
    }

    public enum Block {
        NEVER, MAY, ALWAYS
    }

    public enum Kind {
        AGENT, KNOWLEDGE_BASE, MCP_SERVER, SKILL, TOOL
    }

    public enum Source {
        DEPLOYED, DRAFT, PUBLISHED
    }

    public enum State {
        AVAILABLE, HIDDEN, UNAVAILABLE, UNREADABLE
    }

    public record Tool(
        Kind kind, String label, String componentName, String name, Approval approval, Block block,
        @Nullable String viaAgent, int depth, State state) {
    }
}
