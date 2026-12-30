/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.variable.facade;

import com.bytechef.ee.platform.variable.domain.Variable;
import java.util.List;

/**
 * @version ee
 */
public interface EmbeddedVariableFacade {

    Variable createEmbeddedVariable(long environmentId, String name, String value);

    void deleteEmbeddedVariable(long environmentId, long id);

    List<Variable> getEmbeddedVariables(long environmentId);

    Variable updateEmbeddedVariable(long environmentId, long id, String name, String value);
}
