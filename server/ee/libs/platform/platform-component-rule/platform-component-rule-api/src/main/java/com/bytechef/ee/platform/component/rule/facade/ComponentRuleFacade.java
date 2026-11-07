/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.rule.facade;

import com.bytechef.ee.platform.component.rule.domain.ComponentRule;
import com.bytechef.ee.platform.component.rule.domain.ComponentRuleSettings;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface ComponentRuleFacade {

    void deleteComponentRule(long id);

    List<ComponentRule> getComponentRules(@Nullable String componentName, @Nullable Long workspaceId);

    ComponentRuleSettings getSettings(@Nullable Long workspaceId);

    boolean isSettingsInherited(@Nullable Long workspaceId);

    ComponentRuleSettings resetSettings(long workspaceId);

    ComponentRule saveComponentRule(ComponentRule componentRule);

    ComponentRuleSettings saveSettings(ComponentRuleSettings componentRuleSettings, @Nullable Long workspaceId);
}
