/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.tool;

import com.bytechef.ai.tool.advisor.ToolCallBudget;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
final class ByteChefAppUiRun {

    private int contextReads;
    private @Nullable String savedSha256;
    private final @Nullable String startSha256;

    ByteChefAppUiRun(@Nullable String startSha256) {
        this.startSha256 = startSha256;
    }

    boolean canReadContextAgain() {
        return contextReads < ToolCallBudget.MAX_IDENTICAL_CALLS;
    }

    @Nullable
    String getLastSha256() {
        return savedSha256 == null ? startSha256 : savedSha256;
    }

    boolean isSourceChanged() {
        return !Objects.equals(getLastSha256(), startSha256);
    }

    void recordContextRead() {
        contextReads++;
    }

    void recordSave(String sha256) {
        savedSha256 = sha256;
    }
}
