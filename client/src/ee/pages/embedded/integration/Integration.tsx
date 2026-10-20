import {ResizableHandle, ResizablePanel, ResizablePanelGroup} from '@/components/ui/resizable';
import IntegrationHeader from '@/ee/pages/embedded/integration/components/integration-header/IntegrationHeader';
import IntegrationsLeftSidebar from '@/ee/pages/embedded/integration/components/integrations-sidebar/IntegrationsLeftSidebar';
import {useIntegration} from '@/ee/pages/embedded/integration/hooks/useIntegration';
import {useEmbeddedWorkflowReadOnly} from '@/ee/pages/embedded/shared/hooks/useEmbeddedWorkflowReadOnly';
import {WebhookTriggerTestApi} from '@/ee/shared/middleware/embedded/configuration';
import {useCreateConnectionMutation} from '@/ee/shared/mutations/embedded/connections.mutations';
import {useGetComponentDefinitionsQuery} from '@/ee/shared/queries/embedded/componentDefinitions.queries';
import {ConnectionKeys, useGetConnectionTagsQuery} from '@/ee/shared/queries/embedded/connections.queries';
import {useGetIntegrationQuery} from '@/ee/shared/queries/embedded/integrations.queries';
import WorkflowEditorLayout from '@/pages/platform/workflow-editor/WorkflowEditorLayout';
import WorkflowExecutionsTestOutput from '@/pages/platform/workflow-editor/components/WorkflowExecutionsTestOutput';
import {useRun} from '@/pages/platform/workflow-editor/hooks/useRun';
import useTestRunChatTrigger from '@/pages/platform/workflow-editor/hooks/useTestRunChatTrigger';
import WorkflowEditorReadOnlyProvider from '@/pages/platform/workflow-editor/providers/WorkflowEditorReadOnlyProvider';
import {WorkflowEditorProvider} from '@/pages/platform/workflow-editor/providers/workflowEditorProvider';
import useWorkflowDataStore from '@/pages/platform/workflow-editor/stores/useWorkflowDataStore';
import WorkflowTestRunLeaveDialog from '@/shared/components/WorkflowTestRunLeaveDialog';
import useCopilotLayoutShifted from '@/shared/components/copilot/hooks/useCopilotLayoutShifted';
import {useWorkflowTestRunGuard} from '@/shared/hooks/useWorkflowTestRunGuard';
import {PlatformType} from '@/shared/middleware/graphql';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {twMerge} from 'tailwind-merge';
import {useShallow} from 'zustand/react/shallow';

const Integration = () => {
    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);
    const {workflow} = useWorkflowDataStore(
        useShallow((state) => ({
            workflow: state.workflow,
        }))
    );

    const {cancelLeave, confirmLeave, showLeaveDialog, workflowIsRunning, workflowTestExecution} =
        useWorkflowTestRunGuard(workflow.id, currentEnvironmentId);

    const {
        bottomResizablePanelRef,
        cancelWorkflowQueries,
        deleteClusterElementParameterMutation,
        deleteWorkflowNodeParameterMutation,
        handleIntegrationClick,
        handleWorkflowExecutionsTestOutputCloseClick,
        integrationId,
        integrationWorkflowId,
        invalidateWorkflowQueries,
        leftSidebarOpen,
        sidebarLoaded,
        updateClusterElementParameterMutation,
        updateWorkflowEditorMutation,
        updateWorkflowMutation,
        updateWorkflowNodeParameterMutation,
        useGetConnectionsQuery,
    } = useIntegration();

    const {data: integration} = useGetIntegrationQuery(integrationId, undefined, !!integrationId);

    const {runDisabled} = useRun();

    const chatTrigger = useTestRunChatTrigger(workflow);

    const readOnly = useEmbeddedWorkflowReadOnly();

    const copilotLayoutShifted = useCopilotLayoutShifted();

    return (
        <WorkflowEditorReadOnlyProvider readOnly={readOnly}>
            <div className="flex w-full">
                <WorkflowTestRunLeaveDialog onCancel={cancelLeave} onConfirm={confirmLeave} open={showLeaveDialog} />

                <div className="h-full shrink-0 overflow-hidden">
                    <div
                        className={twMerge(
                            'h-full w-[355px] transition-[margin-left,opacity] duration-300 ease-[cubic-bezier(0.33,1,0.68,1)]',
                            leftSidebarOpen ? 'ml-0 opacity-100' : 'ml-[-355px] opacity-0'
                        )}
                    >
                        {sidebarLoaded && (
                            <IntegrationsLeftSidebar
                                bottomResizablePanelRef={bottomResizablePanelRef}
                                currentWorkflowId={workflow.id!}
                                integrationId={integrationId}
                                onIntegrationClick={handleIntegrationClick}
                            />
                        )}
                    </div>
                </div>

                <div className="flex w-full min-w-0 flex-col">
                    {!!integrationId && (
                        <IntegrationHeader
                            bottomResizablePanelRef={bottomResizablePanelRef}
                            chatTrigger={chatTrigger}
                            integrationId={integrationId}
                            integrationWorkflowId={integrationWorkflowId}
                            runDisabled={runDisabled}
                            updateWorkflowMutation={updateWorkflowMutation}
                        />
                    )}

                    <div className="flex flex-1">
                        <ResizablePanelGroup className="flex-1 bg-surface-main" orientation="vertical">
                            <ResizablePanel className="relative flex" defaultSize={650}>
                                <WorkflowEditorProvider
                                    value={{
                                        ConnectionKeys: ConnectionKeys,
                                        cancelWorkflowQueries,
                                        codeWorkflow: integration?.codeWorkflow,
                                        codeWorkflowLanguage: integration?.codeWorkflowLanguage,
                                        deleteClusterElementParameterMutation,
                                        deleteWorkflowNodeParameterMutation,
                                        invalidateWorkflowQueries,
                                        platformType: PlatformType.Embedded,
                                        updateClusterElementParameterMutation,
                                        updateWorkflowMutation: updateWorkflowEditorMutation,
                                        updateWorkflowNodeParameterMutation,
                                        useCreateConnectionMutation: useCreateConnectionMutation,
                                        useGetComponentDefinitionsQuery: useGetComponentDefinitionsQuery,
                                        useGetConnectionTagsQuery: useGetConnectionTagsQuery,
                                        useGetConnectionsQuery,
                                        webhookTriggerTestApi: new WebhookTriggerTestApi(),
                                    }}
                                >
                                    {!!integrationId && (
                                        <WorkflowEditorLayout
                                            internalOnlyVisible={true}
                                            leftSidebarOpen={leftSidebarOpen}
                                            registerCommands={true}
                                            runDisabled={runDisabled}
                                            showWorkflowInputs={true}
                                        />
                                    )}
                                </WorkflowEditorProvider>
                            </ResizablePanel>

                            <ResizableHandle className="bg-transparent aria-[orientation=horizontal]:-top-1.5 aria-[orientation=horizontal]:h-0" />

                            <ResizablePanel
                                className={twMerge(
                                    'bg-surface-main px-3 pb-3',
                                    leftSidebarOpen && 'pl-0',
                                    copilotLayoutShifted && 'pr-0'
                                )}
                                defaultSize={0}
                                panelRef={bottomResizablePanelRef}
                            >
                                <WorkflowExecutionsTestOutput
                                    onCloseClick={handleWorkflowExecutionsTestOutputCloseClick}
                                    workflowIsRunning={workflowIsRunning}
                                    workflowTestExecution={workflowTestExecution}
                                />
                            </ResizablePanel>
                        </ResizablePanelGroup>
                    </div>
                </div>
            </div>
        </WorkflowEditorReadOnlyProvider>
    );
};

export default Integration;
