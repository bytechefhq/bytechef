/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.ee.automation.app.dto.AppCommitDTO;
import com.bytechef.ee.automation.app.dto.AppDraftDTO;
import com.bytechef.ee.automation.app.dto.AppNeedsUpdateDTO;
import com.bytechef.ee.automation.app.dto.ProposedAppNeeds;
import com.bytechef.ee.automation.app.needs.AppNeeds;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AppDraftFacade {

    AppDraftDTO accept(
        long appId, @Nullable String sourceSha256, @Nullable String acceptedSourceSha256, String needsSha256);

    AppDraftDTO discardProposal(long appId, String expectedNeedsSha256);

    AppDraftDTO getDraft(long appId);

    AppDraftDTO proposeNeeds(long appId, ProposedAppNeeds proposedNeeds, String expectedNeedsSha256);

    AppCommitDTO setCommit(long appId, @Nullable String gitRef, String gitCommitSha);

    AppDraftDTO updateNeeds(long appId, AppNeeds needs);

    AppDraftDTO updateNeeds(long appId, AppNeeds needs, NeedsAcceptance needsAcceptance);

    AppDraftDTO updateNeeds(long appId, AppNeeds needs, String expectedNeedsSha256);

    AppNeedsUpdateDTO updateNeeds(long appId, AppNeeds needs, NeedsAcceptance needsAcceptance, boolean keepAgents);

    enum NeedsAcceptance {
        ACCEPT, ACCEPT_KEEPING_REMOVED_WORKFLOWS, LEAVE_UNACCEPTED
    }
}
