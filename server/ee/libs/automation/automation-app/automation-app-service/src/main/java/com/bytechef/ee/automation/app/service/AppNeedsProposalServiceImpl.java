/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.service;

import com.bytechef.ee.automation.app.domain.AppNeedsProposal;
import com.bytechef.ee.automation.app.repository.AppNeedsProposalRepository;
import com.bytechef.platform.annotation.ConditionalOnEEVersion;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
@Service
@Transactional
@ConditionalOnEEVersion
public class AppNeedsProposalServiceImpl implements AppNeedsProposalService {

    private final AppNeedsProposalRepository appNeedsProposalRepository;

    @SuppressFBWarnings("EI")
    public AppNeedsProposalServiceImpl(AppNeedsProposalRepository appNeedsProposalRepository) {
        this.appNeedsProposalRepository = appNeedsProposalRepository;
    }

    @Override
    public void deleteAppNeedsProposal(long appId) {
        appNeedsProposalRepository.deleteAllByAppId(appId);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AppNeedsProposal> fetchAppNeedsProposal(long appId) {
        return appNeedsProposalRepository.findByAppId(appId);
    }

    @Override
    public AppNeedsProposal replace(AppNeedsProposal appNeedsProposal) {
        appNeedsProposalRepository.deleteAllByAppId(appNeedsProposal.getAppId());

        return appNeedsProposalRepository.save(appNeedsProposal);
    }
}
