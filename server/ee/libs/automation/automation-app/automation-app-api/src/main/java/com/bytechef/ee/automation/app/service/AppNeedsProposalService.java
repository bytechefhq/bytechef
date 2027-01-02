/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.service;

import com.bytechef.ee.automation.app.domain.AppNeedsProposal;
import java.util.Optional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AppNeedsProposalService {

    void deleteAppNeedsProposal(long appId);

    Optional<AppNeedsProposal> fetchAppNeedsProposal(long appId);

    AppNeedsProposal replace(AppNeedsProposal appNeedsProposal);
}
