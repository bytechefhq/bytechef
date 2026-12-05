/// <reference types="vite-plugin-svgr/client" />

import Button from '@/components/Button/Button';
import CopyButton from '@/components/CopyButton/CopyButton';
import {Input} from '@/components/Input/Input';
import LoadingIcon from '@/components/LoadingIcon';
import {Alert, AlertDescription, AlertTitle} from '@/components/ui/alert';
import {OutputTabSkeleton} from '@/pages/platform/workflow-editor/components/WorkflowEditorSkeletons';
import OutputSchemaCreationControls from '@/pages/platform/workflow-editor/components/node-details-tabs/output-tab/OutputSchemaCreationControls';
import OutputSchemaDisplay from '@/pages/platform/workflow-editor/components/node-details-tabs/output-tab/OutputSchemaDisplay';
import OutputTabNoOutputNotice from '@/pages/platform/workflow-editor/components/node-details-tabs/output-tab/OutputTabNoOutputNotice';
import OutputTabSampleDataDialog from '@/pages/platform/workflow-editor/components/node-details-tabs/output-tab/OutputTabSampleDataDialog';
import OutputTabTestErrorAlert from '@/pages/platform/workflow-editor/components/node-details-tabs/output-tab/OutputTabTestErrorAlert';
import OutputTabTruncatedOutputNotice from '@/pages/platform/workflow-editor/components/node-details-tabs/output-tab/OutputTabTruncatedOutputNotice';
import DialogLoader from '@/shared/components/DialogLoader';
import {TriggerType} from '@/shared/middleware/platform/configuration';
import {NodeDataType, PropertyAllType} from '@/shared/types';
import {AlertCircleIcon} from 'lucide-react';
import {Suspense} from 'react';
import {twMerge} from 'tailwind-merge';

import useOutputTab from './hooks/useOutputTab';

interface OutputTabProps {
    clusterElementType?: string;
    connectionMissing: boolean;
    currentNode: NodeDataType;
    currentOperationProperties?: PropertyAllType[];
    missingRequiredProperties?: string[];
    onMissingRequiredPropertiesClick?: () => void;
    outputDefined?: boolean;
    outputFileEntry?: boolean;
    outputFunctionDefined?: boolean;
    parentWorkflowNodeName?: string;
    resumePerformFunctionDefined?: boolean;
    variablePropertiesDefined?: boolean;
    workflowId: string;
}

const getOperationLabel = (clusterElementType: string | undefined, currentNode: NodeDataType) => {
    if (clusterElementType === 'tools') {
        return 'Tool';
    }

    return currentNode.trigger ? 'Trigger' : 'Action';
};

const OutputTab = ({
    clusterElementType,
    connectionMissing,
    currentNode,
    currentOperationProperties,
    missingRequiredProperties,
    onMissingRequiredPropertiesClick,
    outputDefined,
    outputFileEntry = false,
    outputFunctionDefined,
    parentWorkflowNodeName,
    resumePerformFunctionDefined = false,
    variablePropertiesDefined = false,
    workflowId,
}: OutputTabProps) => {
    const {
        clearTestOutputError,
        handleClusterElementTestSubmit,
        handleNoOutputNoticeDismiss,
        handlePredefinedOutputSchemaClick,
        handleSampleDataDialogFileUpload,
        handleSampleDataDialogUpload,
        handleTestCancelClick,
        handleTestOperationClick,
        hasClusterElementProperties,
        outputSchema,
        placeholder,
        sampleOutput,
        sampleOutputTruncated,
        saveClusterElementTestOutputMutationPending,
        saveWorkflowNodeTestOutputMutation,
        saveWorkflowNodeTestOutputMutationPending,
        setShowUploadDialog,
        showUploadDialog,
        testOutputError,
        testOutputResponse,
        testReturnedNoOutput,
        testing,
        uploadSampleOutputRequestMutationPending,
        variableOutputSchema,
        variableSampleOutput,
        webhookTestCancelEnabled,
        webhookTestUrl,
        workflowNodeOutputLoading,
    } = useOutputTab({
        clusterElementType,
        currentNode,
        currentOperationProperties,
        parentWorkflowNodeName,
        workflowId,
    });

    const operationLabel = getOperationLabel(clusterElementType, currentNode);

    if (!testing && workflowNodeOutputLoading) {
        return <OutputTabSkeleton />;
    }

    if (!testing && outputFunctionDefined && !outputSchema && !variableOutputSchema) {
        return <div className="p-4 text-sm text-muted-foreground">No output schema to show.</div>;
    }

    return (
        <div className="h-full p-4">
            {!testing && (outputSchema || variableOutputSchema) && (
                <div className="h-full">
                    <OutputSchemaDisplay
                        clusterElementType={clusterElementType}
                        connectionMissing={connectionMissing}
                        currentNode={currentNode}
                        currentOperationProperties={currentOperationProperties}
                        handleClusterElementTestSubmit={handleClusterElementTestSubmit}
                        handlePredefinedOutputSchemaClick={handlePredefinedOutputSchemaClick}
                        handleTestOperationClick={handleTestOperationClick}
                        isClusterElement={!!clusterElementType}
                        missingRequiredProperties={missingRequiredProperties}
                        onMissingRequiredPropertiesClick={onMissingRequiredPropertiesClick}
                        outputDefined={outputDefined}
                        outputSchema={outputSchema}
                        resumePerformFunctionDefined={resumePerformFunctionDefined}
                        sampleOutput={sampleOutput}
                        saveClusterElementTestOutputMutationPending={saveClusterElementTestOutputMutationPending}
                        saveWorkflowNodeTestOutputMutation={saveWorkflowNodeTestOutputMutation}
                        setShowUploadDialog={setShowUploadDialog}
                        showClusterElementTestButton={hasClusterElementProperties}
                        testErrorAlert={
                            testOutputError && (
                                <OutputTabTestErrorAlert
                                    className="mb-3"
                                    onDismiss={clearTestOutputError}
                                    testOutputError={testOutputError}
                                />
                            )
                        }
                        testNotice={
                            (testReturnedNoOutput || sampleOutputTruncated) && (
                                <>
                                    {testReturnedNoOutput && (
                                        <OutputTabNoOutputNotice
                                            className="mb-3"
                                            onDismiss={handleNoOutputNoticeDismiss}
                                            operationLabel={operationLabel}
                                        />
                                    )}

                                    {sampleOutputTruncated && <OutputTabTruncatedOutputNotice className="mb-3" />}
                                </>
                            )
                        }
                        testOutputResponse={testOutputResponse}
                        variableOutputSchema={variableOutputSchema}
                        variablePropertiesDefined={variablePropertiesDefined}
                        variableSampleOutput={variableSampleOutput}
                    />
                </div>
            )}

            {!testing && !outputSchema && !variablePropertiesDefined && (
                <div className="absolute inset-0 flex flex-col px-4">
                    {testOutputError && (
                        <OutputTabTestErrorAlert
                            className="mt-4"
                            onDismiss={clearTestOutputError}
                            testOutputError={testOutputError}
                        />
                    )}

                    {testReturnedNoOutput && (
                        <OutputTabNoOutputNotice
                            className="mt-4"
                            onDismiss={handleNoOutputNoticeDismiss}
                            operationLabel={operationLabel}
                        />
                    )}

                    <div className="min-h-0 flex-1">
                        <OutputSchemaCreationControls
                            clusterElementType={clusterElementType}
                            connectionMissing={connectionMissing}
                            currentNode={currentNode}
                            currentOperationProperties={currentOperationProperties}
                            handleClusterElementTestSubmit={handleClusterElementTestSubmit}
                            handleTestOperationClick={handleTestOperationClick}
                            missingRequiredProperties={missingRequiredProperties}
                            onMissingRequiredPropertiesClick={onMissingRequiredPropertiesClick}
                            outputDefined={outputDefined}
                            saveClusterElementTestOutputMutationPending={saveClusterElementTestOutputMutationPending}
                            saveWorkflowNodeTestOutputMutationPending={saveWorkflowNodeTestOutputMutationPending}
                            setShowUploadDialog={setShowUploadDialog}
                            showClusterElementTestButton={hasClusterElementProperties}
                            showUploadSampleOutputButton={outputDefined}
                            testable={!currentNode.taskDispatcher && !resumePerformFunctionDefined}
                            trigger={currentNode.trigger}
                            uploadSampleOutputRequestMutationPending={uploadSampleOutputRequestMutationPending}
                        />
                    </div>
                </div>
            )}

            {testing && (
                <Suspense
                    fallback={
                        <div className="flex items-center justify-center p-4">
                            <LoadingIcon />

                            <span>Loading Testing UI...</span>
                        </div>
                    }
                >
                    <div className="absolute inset-0 flex flex-col gap-6 px-4 pt-4">
                        <div
                            className={twMerge(
                                'flex',
                                currentNode.trigger &&
                                    currentNode.triggerType !== TriggerType.Polling &&
                                    currentNode.triggerType !== TriggerType.Hybrid &&
                                    'w-full items-center justify-between',
                                (currentNode.triggerType === TriggerType.Polling ||
                                    currentNode.triggerType === TriggerType.Hybrid) &&
                                    'flex-col gap-2'
                            )}
                        >
                            <div className="flex h-9 items-center gap-2">
                                <LoadingIcon className="m-0" />

                                <span className="text-sm font-medium">{`Testing ${clusterElementType === 'tools' ? 'Tool' : currentNode.trigger ? 'Trigger' : 'Action'}`}</span>
                            </div>

                            {currentNode.trigger &&
                                currentNode.triggerType !== TriggerType.Polling &&
                                currentNode.triggerType !== TriggerType.Hybrid && (
                                    <Button
                                        className="flex items-center gap-2"
                                        disabled={!webhookTestCancelEnabled}
                                        label="Cancel"
                                        onClick={handleTestCancelClick}
                                        size="sm"
                                        variant="outline"
                                    />
                                )}
                        </div>

                        {currentNode.trigger &&
                            currentNode.triggerType !== TriggerType.Polling &&
                            currentNode.triggerType !== TriggerType.Hybrid && (
                                <Alert>
                                    <AlertCircleIcon className="size-4" />

                                    <AlertTitle>Action Required</AlertTitle>

                                    <AlertDescription className="flex flex-col gap-1">
                                        {currentNode.triggerType === TriggerType.StaticWebhook ? (
                                            <>
                                                <div>Please call the following webhook test URL</div>
                                                <div className="relative">
                                                    <Input className="pr-8" disabled value={webhookTestUrl} />

                                                    <CopyButton
                                                        aria-label="Copy webhook test URL"
                                                        className="absolute top-1.5 right-1"
                                                        iconClassName="text-content-neutral-tertiary"
                                                        size="iconXs"
                                                        value={webhookTestUrl ?? ''}
                                                        variant="ghost"
                                                    />
                                                </div>
                                                <div>by sending sample data</div>{' '}
                                            </>
                                        ) : (
                                            <div>
                                                Please go to your service and make an action that will activate this
                                                trigger
                                            </div>
                                        )}
                                    </AlertDescription>
                                </Alert>
                            )}
                    </div>
                </Suspense>
            )}

            {showUploadDialog && (
                <Suspense fallback={<DialogLoader />}>
                    <OutputTabSampleDataDialog
                        fileUploadEnabled={outputFileEntry}
                        onClose={() => setShowUploadDialog(false)}
                        onFileUpload={handleSampleDataDialogFileUpload}
                        onUpload={handleSampleDataDialogUpload}
                        open={showUploadDialog}
                        placeholder={placeholder || sampleOutput}
                        workflowId={workflowId}
                        workflowNodeName={currentNode.name}
                    />
                </Suspense>
            )}
        </div>
    );
};

export default OutputTab;
