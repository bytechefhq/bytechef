/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.dto;

import com.bytechef.ee.automation.app.domain.App;
import com.bytechef.ee.automation.app.domain.AppKind;
import com.bytechef.ee.automation.app.needs.AppNeedRules;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@SuppressFBWarnings("EI")
public record AppDraftDTO(
    long appId, AppKind kind, boolean accepted, @Nullable Instant acceptedDate, AppNeeds needs, String needsSha256,
    String needsWithSchemasSha256, boolean needsAccepted, @Nullable AppNeedsProposalDTO proposal,
    @Nullable AppNeeds acceptedNeeds, String acceptedNeedsSha256,
    @Nullable String sourceSha256, boolean sourceAccepted,
    @Nullable String acceptedSourceSha256, boolean sourceUnread, @Nullable String gitRef, @Nullable String gitCommitSha,
    @Nullable String acceptedGitRef, @Nullable String acceptedGitCommitSha) {

    public static AppDraftDTO of(
        App app, @Nullable AppNeedsProposalDTO proposal, @Nullable String sourceSha256, boolean sourceAccepted) {

        AppNeeds needs = app.getNeeds();
        AppNeeds acceptedNeeds = app.getAcceptedNeeds();

        boolean needsAccepted = app.areNeedsAccepted();

        return new AppDraftDTO(
            app.getId(), app.getKind(), needsAccepted && (app.getKind() == AppKind.STANDALONE || sourceAccepted),
            app.getAcceptedDate(), needs, AppNeedRules.hash(needs), AppNeedRules.hashWithSchemas(needs),
            needsAccepted, proposal, acceptedNeeds,
            AppNeedRules.hash(acceptedNeeds == null ? AppNeeds.empty() : acceptedNeeds),
            sourceSha256, sourceAccepted, app.getAcceptedSourceHash(), app.isSourceUnread(), app.getGitRef(),
            app.getGitCommitSha(),
            app.getAcceptedGitRef(), app.getAcceptedGitCommitSha());
    }
}
