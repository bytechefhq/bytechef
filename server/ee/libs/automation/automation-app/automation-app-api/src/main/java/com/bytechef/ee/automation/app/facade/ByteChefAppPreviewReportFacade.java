/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.ee.automation.app.dto.ByteChefAppPreviewReportDTO;
import java.util.Optional;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface ByteChefAppPreviewReportFacade {

    Optional<ByteChefAppPreviewReportDTO> getLatestReport(long appId, String sha256);

    Optional<ByteChefAppPreviewReportDTO> getReport(long appId, String sha256);

    void report(long appInstanceId, ByteChefAppPreviewReportDTO report);
}
