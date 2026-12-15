import Button from '@/components/Button/Button';
import LoadingIcon from '@/components/LoadingIcon';
import useDataStreamTestStep from '@/pages/platform/cluster-element-editor/data-stream-editor/hooks/useDataStreamTestStep';
import PropertyField from '@/pages/platform/workflow-editor/components/PropertyField';
import SchemaProperties from '@/pages/platform/workflow-editor/components/SchemaProperties';
import {PropertyAllType} from '@/shared/types';
import {AlertCircleIcon, PlayIcon} from 'lucide-react';

type DataStreamTestStepContentPropsType = ReturnType<typeof useDataStreamTestStep> & {
    description: string;
    errorMessage: string;
    runningLabel: string;
    showCopyButton?: boolean;
    title: string;
};

export default function DataStreamTestStepContent({
    description,
    errorMessage,
    handleTestClick,
    hasItems,
    hasProperties,
    outputFetching,
    outputSchema,
    rootWorkflowNodeName,
    runningLabel,
    sampleOutput,
    showCopyButton,
    testError,
    testing,
    title,
}: Readonly<DataStreamTestStepContentPropsType>) {
    return (
        <div className="space-y-6 py-4">
            <div>
                <h2 className="text-lg font-semibold">{title}</h2>

                <p className="mt-1 text-sm text-muted-foreground">{description}</p>
            </div>

            {testError && !testing && (
                <div className="flex items-center gap-2 rounded-md border border-destructive/50 bg-destructive/10 p-3 text-sm text-destructive">
                    <AlertCircleIcon className="size-4 shrink-0" />

                    <div>
                        <p className="font-medium">Test failed</p>

                        <p className="mt-1 text-destructive/80">{errorMessage}</p>
                    </div>
                </div>
            )}

            {!testing && !outputSchema && (
                <div className="flex items-center justify-center py-8">
                    <Button icon={<PlayIcon />} label={testError ? 'Retry' : 'Test'} onClick={handleTestClick} />
                </div>
            )}

            {!testing && outputSchema && (
                <div>
                    <div className="mb-2 flex items-center justify-between">
                        <h3 className="text-sm text-content-neutral-secondary">Output Schema</h3>

                        <Button
                            disabled={testing}
                            icon={<PlayIcon />}
                            label="Retest"
                            onClick={handleTestClick}
                            size="sm"
                            variant="outline"
                        />
                    </div>

                    <PropertyField
                        label={rootWorkflowNodeName}
                        property={outputSchema}
                        sampleOutput={sampleOutput}
                        showCopyButton={showCopyButton}
                        valueToCopy={'${' + rootWorkflowNodeName + '}'}
                        workflowNodeName={rootWorkflowNodeName}
                    />

                    {hasProperties && sampleOutput && (
                        <SchemaProperties
                            properties={(outputSchema as PropertyAllType).properties!}
                            sampleOutput={sampleOutput}
                            showCopyButton={showCopyButton}
                            workflowNodeName={rootWorkflowNodeName}
                        />
                    )}

                    {hasItems && sampleOutput && (
                        <div className="ml-3 flex flex-col overflow-y-auto border-l border-l-border/50 pl-1">
                            <SchemaProperties
                                properties={(outputSchema as PropertyAllType).items!}
                                sampleOutput={sampleOutput}
                                showCopyButton={showCopyButton}
                                workflowNodeName={rootWorkflowNodeName}
                            />
                        </div>
                    )}
                </div>
            )}

            {testing && (
                <div className="flex items-center justify-center gap-2 py-8">
                    <LoadingIcon />

                    <span className="text-lg">{runningLabel}</span>
                </div>
            )}

            {outputFetching && !outputSchema && !testing && (
                <div className="flex items-center gap-2 text-sm text-muted-foreground">
                    <LoadingIcon />

                    <span>Loading output...</span>
                </div>
            )}
        </div>
    );
}
