import {ResizableHandle, ResizablePanel, ResizablePanelGroup} from '@/components/ui/resizable';
import AutomationEditorHeader from '@/ee/pages/embedded/automation/components/automation-editor/AutomationEditorHeader';
import AutomationEditorLeftSidebar from '@/ee/pages/embedded/automation/components/automation-editor/AutomationEditorLeftSidebar';
import {useAutomationEditorSidebarStore} from '@/ee/pages/embedded/automation/components/automation-editor/stores/useAutomationEditorSidebarStore';
import {useEmbeddedWorkflowReadOnly} from '@/ee/pages/embedded/shared/hooks/useEmbeddedWorkflowReadOnly';
import {useGetComponentDefinitionsQuery} from '@/ee/shared/queries/embedded/componentDefinitions.queries';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import WorkflowEditorLayout from '@/pages/platform/workflow-editor/WorkflowEditorLayout';
import WorkflowExecutionsTestOutput from '@/pages/platform/workflow-editor/components/WorkflowExecutionsTestOutput';
import {useRun} from '@/pages/platform/workflow-editor/hooks/useRun';
import useTestRunChatTrigger from '@/pages/platform/workflow-editor/hooks/useTestRunChatTrigger';
import WorkflowEditorReadOnlyProvider from '@/pages/platform/workflow-editor/providers/WorkflowEditorReadOnlyProvider';
import {RequestI, WorkflowEditorProvider} from '@/pages/platform/workflow-editor/providers/workflowEditorProvider';
import useDataPillPanelStore from '@/pages/platform/workflow-editor/stores/useDataPillPanelStore';
import useWorkflowDataStore from '@/pages/platform/workflow-editor/stores/useWorkflowDataStore';
import useWorkflowEditorStore from '@/pages/platform/workflow-editor/stores/useWorkflowEditorStore';
import useWorkflowNodeDetailsPanelStore from '@/pages/platform/workflow-editor/stores/useWorkflowNodeDetailsPanelStore';
import useWorkflowTestChatStore from '@/pages/platform/workflow-editor/stores/useWorkflowTestChatStore';
import WorkflowTestRunLeaveDialog from '@/shared/components/WorkflowTestRunLeaveDialog';
import useCopilotLayoutShifted from '@/shared/components/copilot/hooks/useCopilotLayoutShifted';
import useCopilotPostTurnRegistry from '@/shared/components/copilot/stores/useCopilotPostTurnRegistry';
import useCopilotStateContributorRegistry from '@/shared/components/copilot/stores/useCopilotStateContributorRegistry';
import {Source} from '@/shared/components/copilot/stores/useCopilotStore';
import {useWorkflowTestRunGuard} from '@/shared/hooks/useWorkflowTestRunGuard';
import {WebhookTriggerTestApi} from '@/shared/middleware/automation/configuration';
import {PlatformType, useAutomationProjectsQuery} from '@/shared/middleware/graphql';
import {useCreateConnectionMutation} from '@/shared/mutations/automation/connections.mutations';
import {useUpdateWorkflowMutation} from '@/shared/mutations/automation/workflows.mutations';
import {
    useDeleteClusterElementParameterMutation,
    useDeleteWorkflowNodeParameterMutation,
    useUpdateClusterElementParameterMutation,
    useUpdateWorkflowNodeParameterMutation,
} from '@/shared/mutations/platform/workflowNodeParameters.mutations';
import useUpdatePlatformWorkflowMutation from '@/shared/mutations/platform/workflows.mutations';
import {
    ConnectionKeys,
    useGetConnectionTagsQuery,
    useGetWorkspaceConnectionsQuery,
} from '@/shared/queries/automation/connections.queries';
import {WorkflowKeys, useGetWorkflowQuery} from '@/shared/queries/automation/workflows.queries';
import {WorkflowTestConfigurationKeys} from '@/shared/queries/platform/workflowTestConfigurations.queries';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {useQueryClient} from '@tanstack/react-query';
import {useEffect, useRef} from 'react';
import {PanelImperativeHandle} from 'react-resizable-panels';
import {useParams} from 'react-router-dom';
import {twMerge} from 'tailwind-merge';
import {useShallow} from 'zustand/react/shallow';

const Automation = () => {
    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);
    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const connectionTagsQueryResult = useGetConnectionTagsQuery();

    const {setWorkflow, workflow} = useWorkflowDataStore(
        useShallow((state) => ({
            setWorkflow: state.setWorkflow,
            workflow: state.workflow,
        }))
    );

    const leftSidebarOpen = useAutomationEditorSidebarStore((state) => state.leftSidebarOpen);
    const setDataPillPanelOpen = useDataPillPanelStore((state) => state.setDataPillPanelOpen);
    const setWorkflowTestChatPanelOpen = useWorkflowTestChatStore((state) => state.setWorkflowTestChatPanelOpen);

    const bottomResizablePanelRef = useRef<PanelImperativeHandle>(null);

    const {workflowUuid} = useParams();

    const chatTrigger = useTestRunChatTrigger(workflow);

    const {cancelLeave, confirmLeave, showLeaveDialog, workflowIsRunning, workflowTestExecution} =
        useWorkflowTestRunGuard(workflow.id, currentEnvironmentId);

    const queryClient = useQueryClient();

    const {data: projectsData} = useAutomationProjectsQuery();

    const projects = projectsData?.automationProjects ?? [];

    const currentProject = projects.find((automationProject) =>
        automationProject.workflowTemplates.some((projectWorkflow) => projectWorkflow.workflowUuid === workflowUuid)
    );

    const projectId = currentProject?.id ?? '';

    const workflowId = currentProject?.workflowTemplates.find(
        (projectWorkflow) => projectWorkflow.workflowUuid === workflowUuid
    )?.workflowId;

    const {data: currentWorkflow, isLoading: isWorkflowLoading} = useGetWorkflowQuery(workflowId!, !!workflowId);

    const {runDisabled} = useRun();

    const readOnly = useEmbeddedWorkflowReadOnly();

    const copilotLayoutShifted = useCopilotLayoutShifted();

    const useGetConnectionsQuery = (request: RequestI, enabled?: boolean) =>
        useGetWorkspaceConnectionsQuery(
            {
                environmentId: currentEnvironmentId,
                id: currentWorkspaceId!,
                ...request,
            },
            enabled
        );

    const deleteWorkflowNodeParameterMutation = useDeleteWorkflowNodeParameterMutation();

    const deleteClusterElementParameterMutation = useDeleteClusterElementParameterMutation();

    const invalidateAutomationProjects = () => queryClient.invalidateQueries({queryKey: ['automationProjects']});

    const updateClusterElementParameterMutation = useUpdateClusterElementParameterMutation({
        onSuccess: () => {
            void invalidateAutomationProjects();
        },
    });

    const updateWorkflowNodeParameterMutation = useUpdateWorkflowNodeParameterMutation({
        onSuccess: () => {
            void invalidateAutomationProjects();
        },
    });

    const updateWorkflowEditorMutation = useUpdatePlatformWorkflowMutation({
        onSuccess: () => {
            void invalidateAutomationProjects();
        },
        useUpdateWorkflowMutation,
        workflowId: workflow.id!,
        workflowKeys: WorkflowKeys,
    });

    const cancelWorkflowQueries = () => queryClient.cancelQueries({queryKey: WorkflowKeys.workflow(workflowId!)});

    const invalidateWorkflowQueries = () =>
        queryClient.invalidateQueries({queryKey: WorkflowKeys.workflow(workflowId!)});

    const handleWorkflowExecutionsTestOutputCloseClick = () => {
        bottomResizablePanelRef.current?.resize(0);
    };

    useEffect(() => {
        setDataPillPanelOpen(false);
        setWorkflowTestChatPanelOpen(false);

        useWorkflowNodeDetailsPanelStore.getState().reset();

        const {resetWorkflowTestNodeStates, setWorkflowTestExecution} = useWorkflowEditorStore.getState();

        setWorkflowTestExecution(undefined);
        resetWorkflowTestNodeStates(undefined);
        // eslint-disable-next-line react-hooks/exhaustive-deps
    }, [workflowUuid]);

    useEffect(() => {
        if (currentWorkflow && !isWorkflowLoading) {
            const timeoutId = setTimeout(() => {
                setWorkflow({...currentWorkflow});
            }, 0);

            return () => clearTimeout(timeoutId);
        }
    }, [currentWorkflow, isWorkflowLoading, setWorkflow]);

    useEffect(() => {
        return () => {
            setWorkflow({});
        };
    }, [setWorkflow]);

    useEffect(() => {
        return useCopilotStateContributorRegistry
            .getState()
            .register(() => ({projectOwner: 'EMBEDDED_AUTOMATION_PROJECT'}));
    }, []);

    useEffect(() => {
        return useCopilotPostTurnRegistry.getState().register(Source.WORKFLOW_EDITOR_EMBEDDED_AUTOMATION, () => {
            if (workflowId) {
                void queryClient.invalidateQueries({queryKey: WorkflowKeys.workflow(workflowId)});
            }

            void queryClient.invalidateQueries({queryKey: ['automationProjects']});
            void queryClient.invalidateQueries({queryKey: WorkflowTestConfigurationKeys.workflowTestConfigurations});
        });
    }, [queryClient, workflowId]);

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
                        <AutomationEditorLeftSidebar
                            bottomResizablePanelRef={bottomResizablePanelRef}
                            currentWorkflowId={workflowUuid!}
                        />
                    </div>
                </div>

                <div className="flex w-full min-w-0 flex-col">
                    <AutomationEditorHeader
                        bottomResizablePanelRef={bottomResizablePanelRef}
                        chatTrigger={chatTrigger}
                        currentWorkflowId={workflowUuid!}
                        projectId={projectId}
                        runDisabled={runDisabled}
                        updateWorkflowMutation={updateWorkflowEditorMutation}
                    />

                    <div className="flex flex-1">
                        <ResizablePanelGroup className="flex-1 bg-surface-main" orientation="vertical">
                            <ResizablePanel className="relative flex" defaultSize={650}>
                                <WorkflowEditorProvider
                                    value={{
                                        ConnectionKeys: ConnectionKeys,
                                        automationProjectId: currentProject?.codeWorkflowProject
                                            ? projectId
                                            : undefined,
                                        cancelWorkflowQueries,
                                        codeWorkflow: currentProject?.codeWorkflowProject,
                                        codeWorkflowLanguage: currentProject?.codeWorkflowLanguage ?? undefined,
                                        deleteClusterElementParameterMutation,
                                        deleteWorkflowNodeParameterMutation,
                                        invalidateWorkflowQueries,
                                        platformType: PlatformType.Embedded,
                                        updateClusterElementParameterMutation,
                                        updateWorkflowMutation: updateWorkflowEditorMutation,
                                        updateWorkflowNodeParameterMutation,
                                        useCreateConnectionMutation: useCreateConnectionMutation,
                                        useGetComponentDefinitionsQuery: useGetComponentDefinitionsQuery,
                                        useGetConnectionTagsQuery: () => connectionTagsQueryResult,
                                        useGetConnectionsQuery,
                                        webhookTriggerTestApi: new WebhookTriggerTestApi(),
                                    }}
                                >
                                    {workflow.id && (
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

export default Automation;
