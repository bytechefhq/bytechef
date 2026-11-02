import {ResizableHandle, ResizablePanel, ResizablePanelGroup} from '@/components/ui/resizable';
import EditorGettingStartedOverlay from '@/pages/automation/project/components/editor-getting-started/EditorGettingStartedOverlay';
import ProjectHeader from '@/pages/automation/project/components/project-header/ProjectHeader';
import ProjectsLeftSidebar from '@/pages/automation/project/components/projects-sidebar/ProjectsLeftSidebar';
import {useProject} from '@/pages/automation/project/hooks/useProject';
import {useProjectWorkflowReadOnly} from '@/pages/automation/project/hooks/useProjectWorkflowReadOnly';
import WorkflowEditorLayout from '@/pages/platform/workflow-editor/WorkflowEditorLayout';
import WorkflowExecutionsTestOutput from '@/pages/platform/workflow-editor/components/WorkflowExecutionsTestOutput';
import {useRegisterWorkflowEditorCommands} from '@/pages/platform/workflow-editor/hooks/useRegisterWorkflowEditorCommands';
import {useRun} from '@/pages/platform/workflow-editor/hooks/useRun';
import useTestRunChatTrigger from '@/pages/platform/workflow-editor/hooks/useTestRunChatTrigger';
import WorkflowEditorReadOnlyProvider from '@/pages/platform/workflow-editor/providers/WorkflowEditorReadOnlyProvider';
import {WorkflowEditorProvider} from '@/pages/platform/workflow-editor/providers/workflowEditorProvider';
import useWorkflowDataStore from '@/pages/platform/workflow-editor/stores/useWorkflowDataStore';
import WorkflowTestRunLeaveDialog from '@/shared/components/WorkflowTestRunLeaveDialog';
import useCopilotLayoutShifted from '@/shared/components/copilot/hooks/useCopilotLayoutShifted';
import {useWorkflowTestRunGuard} from '@/shared/hooks/useWorkflowTestRunGuard';
import {WebhookTriggerTestApi} from '@/shared/middleware/automation/configuration';
import {PlatformType} from '@/shared/middleware/graphql';
import {useCreateConnectionMutation} from '@/shared/mutations/automation/connections.mutations';
import {useGetComponentDefinitionsQuery} from '@/shared/queries/automation/componentDefinitions.queries';
import {ConnectionKeys, useGetConnectionTagsQuery} from '@/shared/queries/automation/connections.queries';
import {useGetProjectQuery} from '@/shared/queries/automation/projects.queries';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {twMerge} from 'tailwind-merge';
import {useShallow} from 'zustand/react/shallow';

const Project = () => {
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
        handleEditSubflowClick,
        handleProjectClick,
        handleWorkflowExecutionsTestOutputCloseClick,
        invalidateWorkflowQueries,
        projectId,
        projectLeftSidebarOpen,
        projectWorkflowId,
        sidebarLoaded,
        updateClusterElementParameterMutation,
        updateWorkflowEditorMutation,
        updateWorkflowMutation,
        updateWorkflowNodeParameterMutation,
        useGetConnectionsQuery,
    } = useProject();

    const {data: project} = useGetProjectQuery(projectId, undefined, !!projectId);

    const {runDisabled} = useRun();

    const chatTrigger = useTestRunChatTrigger(workflow);

    useRegisterWorkflowEditorCommands();

    const copilotLayoutShifted = useCopilotLayoutShifted();
    const readOnly = useProjectWorkflowReadOnly();

    return (
        <WorkflowEditorReadOnlyProvider readOnly={readOnly}>
            <div className="flex w-full">
                <WorkflowTestRunLeaveDialog onCancel={cancelLeave} onConfirm={confirmLeave} open={showLeaveDialog} />

                <div className="h-full shrink-0 overflow-hidden">
                    <div
                        className={twMerge(
                            'h-full w-[355px] transition-[margin-left,opacity] duration-300 ease-[cubic-bezier(0.33,1,0.68,1)]',
                            projectLeftSidebarOpen ? 'ml-0 opacity-100' : 'ml-[-355px] opacity-0'
                        )}
                    >
                        {sidebarLoaded && (
                            <ProjectsLeftSidebar
                                bottomResizablePanelRef={bottomResizablePanelRef}
                                currentWorkflowId={workflow.id!}
                                onProjectClick={handleProjectClick}
                                projectId={projectId}
                            />
                        )}
                    </div>
                </div>

                <div className="flex w-full min-w-0 flex-col">
                    {!!projectId && (
                        <ProjectHeader
                            bottomResizablePanelRef={bottomResizablePanelRef}
                            chatTrigger={chatTrigger}
                            codeWorkflow={project?.codeWorkflow}
                            projectId={projectId}
                            projectWorkflowId={projectWorkflowId}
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
                                        codeWorkflow: project?.codeWorkflow,
                                        codeWorkflowLanguage: project?.codeWorkflowLanguage,
                                        deleteClusterElementParameterMutation,
                                        deleteWorkflowNodeParameterMutation,
                                        invalidateWorkflowQueries,
                                        platformType: PlatformType.Automation,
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
                                    {!!projectId && (
                                        <WorkflowEditorLayout
                                            enableUndoRedo={true}
                                            leftSidebarOpen={projectLeftSidebarOpen}
                                            onEditSubflowClick={handleEditSubflowClick}
                                            registerCommands={true}
                                            runDisabled={runDisabled}
                                            showWorkflowInputs={true}
                                        />
                                    )}
                                </WorkflowEditorProvider>

                                {!!projectId && !!projectWorkflowId && (
                                    <EditorGettingStartedOverlay
                                        key={projectWorkflowId}
                                        projectId={+projectId}
                                        projectWorkflowId={+projectWorkflowId}
                                    />
                                )}
                            </ResizablePanel>

                            <ResizableHandle className="bg-transparent aria-[orientation=horizontal]:-top-1.5 aria-[orientation=horizontal]:h-0" />

                            <ResizablePanel
                                className={twMerge(
                                    'bg-surface-main px-3 pb-3',
                                    projectLeftSidebarOpen && 'pl-0',
                                    copilotLayoutShifted && 'pr-0'
                                )}
                                defaultSize={0}
                                panelRef={bottomResizablePanelRef}
                            >
                                <WorkflowExecutionsTestOutput
                                    onCloseClick={handleWorkflowExecutionsTestOutputCloseClick}
                                    onEditSubflowClick={handleEditSubflowClick}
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

export default Project;
