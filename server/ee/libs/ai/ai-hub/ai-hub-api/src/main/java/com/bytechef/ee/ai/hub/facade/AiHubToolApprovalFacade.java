/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.ai.hub.facade;

import com.bytechef.ee.ai.hub.domain.AiHubToolApproval;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AiHubToolApprovalFacade {

    List<AiHubToolApproval> list(long workspaceId, long chatId);

    Resolution resolve(long workspaceId, long approvalId, boolean approved, @Nullable String comment);

    @SuppressFBWarnings("EI")
    record Resolution(AiHubToolApproval approval, @Nullable String runId) {
    }
}
