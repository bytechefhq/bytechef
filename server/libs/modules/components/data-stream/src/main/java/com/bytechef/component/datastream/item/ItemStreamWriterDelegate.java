/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bytechef.component.datastream.item;

import static com.bytechef.component.definition.datastream.ItemWriter.DESTINATION;

import com.bytechef.component.definition.datastream.ItemWriter;
import com.bytechef.platform.component.context.ContextFactory;
import com.bytechef.platform.component.service.ClusterElementDefinitionService;
import com.bytechef.tenant.TenantContext;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.batch.core.BatchStatus;
import org.springframework.batch.core.ExitStatus;
import org.springframework.batch.core.annotation.AfterStep;
import org.springframework.batch.core.step.StepExecution;
import org.springframework.batch.infrastructure.item.Chunk;
import org.springframework.batch.infrastructure.item.ExecutionContext;
import org.springframework.batch.infrastructure.item.ItemStreamException;
import org.springframework.batch.infrastructure.item.ItemStreamWriter;
import org.springframework.core.NestedExceptionUtils;

/**
 * @author Ivica Cardic
 */
public class ItemStreamWriterDelegate extends AbstractItemStreamDelegate
    implements ItemStreamWriter<Map<String, Object>> {

    private static final Logger log = LoggerFactory.getLogger(ItemStreamWriterDelegate.class);

    private final ClusterElementDefinitionService clusterElementDefinitionService;
    private @Nullable ItemWriter itemWriter;

    public ItemStreamWriterDelegate(
        ClusterElementDefinitionService clusterElementDefinitionService, ContextFactory contextFactory) {

        super(DESTINATION, contextFactory);

        this.clusterElementDefinitionService = clusterElementDefinitionService;
    }

    @AfterStep
    public @Nullable ExitStatus afterStep(StepExecution stepExecution) {
        try {
            close();
        } catch (Exception exception) {
            log.error("The destination was not closed correctly", exception);

            if (stepExecution.getStatus() != BatchStatus.COMPLETED) {
                return null;
            }

            Throwable cause = NestedExceptionUtils.getMostSpecificCause(exception);

            String message = "The destination was not closed correctly, so the last rows may not be saved: " +
                (cause.getMessage() == null ? cause.toString() : cause.getMessage());

            ItemStreamException itemStreamException = new ItemStreamException(message);

            itemStreamException.addSuppressed(exception);

            stepExecution.addFailureException(itemStreamException);
            stepExecution.setStatus(BatchStatus.FAILED);

            return ExitStatus.FAILED.addExitDescription(message);
        }

        return null;
    }

    @Override
    public void close() throws ItemStreamException {
        if (itemWriter == null) {
            return;
        }

        ItemWriter openItemWriter = itemWriter;

        itemWriter = null;

        openItemWriter.close();
    }

    @Override
    public void open(ExecutionContext executionContext) throws ItemStreamException {
        ItemStreamExecutionContext itemStreamExecutionContext = new ItemStreamExecutionContext(executionContext);

        TenantContext.runWithTenantId(
            tenantId, () -> itemWriter.open(
                inputParameters, connectionParameters, clusterElementContext, itemStreamExecutionContext));
    }

    @Override
    public void update(ExecutionContext executionContext) throws ItemStreamException {
        ItemStreamExecutionContext itemStreamExecutionContext = new ItemStreamExecutionContext(executionContext);

        TenantContext.runWithTenantId(tenantId, () -> itemWriter.update(
            inputParameters, connectionParameters, clusterElementContext, itemStreamExecutionContext));
    }

    @Override
    public void write(Chunk<? extends Map<String, Object>> chunk) {
        TenantContext.runWithTenantId(tenantId, () -> itemWriter.write(chunk.getItems()));
    }

    protected void doBeforeStep(final StepExecution stepExecution) {
        itemWriter = clusterElementDefinitionService.getClusterElement(
            componentName, componentVersion, clusterElementName);
    }
}
