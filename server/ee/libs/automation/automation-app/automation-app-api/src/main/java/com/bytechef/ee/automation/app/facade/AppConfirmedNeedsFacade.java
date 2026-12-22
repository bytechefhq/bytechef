/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.facade;

import com.bytechef.ee.automation.app.dto.ConfirmedNeedsDTO;
import com.bytechef.ee.automation.app.dto.MissingNeedDTO;
import com.bytechef.ee.automation.app.needs.AppNeedChoices;
import java.util.List;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface AppConfirmedNeedsFacade {

    ConfirmedNeedsDTO getConfirmedNeeds(long appInstanceId);

    List<MissingNeedDTO> getMissingNeeds(long appInstanceId, int projectVersion);

    ConfirmedNeedsDTO confirm(long appInstanceId, int projectVersion, AppNeedChoices choices);

    ConfirmedNeedsDTO withdraw(long appInstanceId, String kind, String key, String needHash);
}
