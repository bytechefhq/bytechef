/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.configuration.promotion.config;

import com.bytechef.ee.automation.promotion.contributor.ProjectDeploymentPromotionExtension;
import com.bytechef.ee.automation.promotion.dto.PromotionDependency;
import com.bytechef.platform.configuration.domain.Environment;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class TestProjectDeploymentPromotionExtension implements ProjectDeploymentPromotionExtension {

    private final List<Call> calls = new CopyOnWriteArrayList<>();

    private volatile List<String> dataTableNames = List.of();
    private volatile Preview preview = Preview.empty();
    private volatile @Nullable String validateRefusal;

    @Override
    public List<String> getDataTableNames(
        long projectId, int projectVersion, @Nullable Long sourceProjectDeploymentId) {

        return dataTableNames;
    }

    @Override
    public Preview preview(
        long sourceProjectDeploymentId, Environment targetEnvironment, @Nullable Long targetProjectDeploymentId,
        int projectVersion, List<PromotionDependency> dependencies) {

        calls.add(
            new Call(
                "preview", sourceProjectDeploymentId, targetEnvironment, targetProjectDeploymentId, projectVersion));

        return preview;
    }

    @Override
    public void validate(
        long sourceProjectDeploymentId, Environment targetEnvironment, @Nullable Long targetProjectDeploymentId,
        int projectVersion) {

        calls.add(
            new Call(
                "validate", sourceProjectDeploymentId, targetEnvironment, targetProjectDeploymentId, projectVersion));

        String refusal = validateRefusal;

        if (refusal != null) {
            throw new IllegalStateException(refusal);
        }
    }

    public List<Call> getCalls() {
        return List.copyOf(calls);
    }

    public void reset() {
        calls.clear();

        dataTableNames = List.of();
        preview = Preview.empty();
        validateRefusal = null;
    }

    public void setDataTableNames(List<String> dataTableNames) {
        this.dataTableNames = List.copyOf(dataTableNames);
    }

    public void setPreview(Preview preview) {
        this.preview = preview;
    }

    public void setValidateRefusal(@Nullable String validateRefusal) {
        this.validateRefusal = validateRefusal;
    }

    public record Call(
        String method, long sourceProjectDeploymentId, Environment targetEnvironment,
        @Nullable Long targetProjectDeploymentId, int projectVersion) {
    }
}
