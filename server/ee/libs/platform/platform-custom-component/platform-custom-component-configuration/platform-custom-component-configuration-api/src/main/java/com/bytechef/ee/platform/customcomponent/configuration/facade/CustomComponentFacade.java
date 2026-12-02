/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.customcomponent.configuration.facade;

import com.bytechef.ee.platform.customcomponent.configuration.domain.CustomComponent;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import java.util.List;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public interface CustomComponentFacade {

    CustomComponent createEmptyCustomComponent(String name, CustomComponent.Language language);

    void delete(Long id);

    void enableCustomComponent(long id, boolean enable);

    CustomComponent getCustomComponent(long id);

    CustomComponentDefinitionRecord getCustomComponentDefinition(Long id);

    List<CustomComponent> getCustomComponents();

    String getCustomComponentSource(long id);

    CustomComponent publishCustomComponent(long id);

    CustomComponent save(byte[] bytes, CustomComponent.Language language);

    CustomComponent updateCustomComponentSource(long id, String content);

    @SuppressFBWarnings("EI")
    record CustomComponentDefinitionRecord(
        List<ActionDefinitionRecord> actions,
        List<TriggerDefinitionRecord> triggers) {
    }

    record ActionDefinitionRecord(String name, String title, String description) {
    }

    record TriggerDefinitionRecord(String name, String title, String description) {
    }
}
