/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.dto;

import com.bytechef.ee.automation.app.domain.App;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public record AppCommitDTO(@Nullable String gitRef, String gitCommitSha, boolean needsAccepted) {

    public static AppCommitDTO of(App app) {
        return new AppCommitDTO(app.getGitRef(), String.valueOf(app.getGitCommitSha()), app.areNeedsAccepted());
    }
}
