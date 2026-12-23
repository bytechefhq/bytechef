/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.tool;

import com.bytechef.ai.tool.advisor.ToolCallBudget;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
final class ByteChefAppUiRun {

    private int contextReads;
    private @Nullable String lastSaveFailure;
    private @Nullable String savedSha256;
    private final @Nullable String startSha256;
    private final List<String> unconfirmedSha256s = new ArrayList<>();

    ByteChefAppUiRun(@Nullable String startSha256) {
        this.startSha256 = startSha256;
    }

    boolean canReadContextAgain() {
        return contextReads < ToolCallBudget.MAX_IDENTICAL_CALLS;
    }

    void confirmSave(@Nullable String currentSha256) {
        if (currentSha256 != null && unconfirmedSha256s.contains(currentSha256)) {
            recordSave(currentSha256);
        } else if (Objects.equals(currentSha256, getLastSha256())) {
            unconfirmedSha256s.clear();
        }
    }

    @Nullable
    String getLastSaveFailure() {
        return lastSaveFailure;
    }

    @Nullable
    String getLastSha256() {
        return savedSha256 == null ? startSha256 : savedSha256;
    }

    @Nullable
    String getUnconfirmedSha256() {
        return unconfirmedSha256s.isEmpty() ? null : unconfirmedSha256s.getLast();
    }

    boolean hasSaved() {
        return savedSha256 != null;
    }

    boolean isSourceChanged() {
        return !Objects.equals(getLastSha256(), startSha256);
    }

    void recordContextRead() {
        contextReads++;
    }

    void recordSave(String sha256) {
        lastSaveFailure = null;
        savedSha256 = sha256;

        unconfirmedSha256s.clear();
    }

    void recordSaveFailure(@Nullable String message) {
        lastSaveFailure = message;
    }

    void recordUnconfirmedSave(String sha256) {
        unconfirmedSha256s.add(sha256);
    }
}
