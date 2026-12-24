import {ReactFlowProvider} from '@xyflow/react';

import './WorkflowEditorLayout.css';

import {IntegrationWorkflowKeys} from '@/ee/shared/queries/embedded/integrationWorkflows.queries';
import ClusterElementsCanvasDialog from '@/pages/platform/workflow-editor/components/ClusterElementsCanvasDialog';
import WorkflowNodeDeleteDialog from '@/pages/platform/workflow-editor/components/WorkflowNodeDeleteDialog';
import WorkflowNodeDetailsPanel from '@/pages/platform/workflow-editor/components/WorkflowNodeDetailsPanel';
import {useClusterElementsCanvasDialogStore} from '@/pages/platform/workflow-editor/components/stores/useClusterElementsCanvasDialogStore';
import WorkflowTestChatPanel from '@/pages/platform/workflow-editor/components/workflow-test-chat/WorkflowTestChatPanel';
import useClusterElementsViewMode from '@/pages/platform/workflow-editor/hooks/useClusterElementsViewMode';
import useCopilotBuildModeReadOnlySync from '@/pages/platform/workflow-editor/hooks/useCopilotBuildModeReadOnlySync';
import useDelayedUnmount from '@/pages/platform/workflow-editor/hooks/useDelayedUnmount';
import useWorkflowEditorLayout from '@/pages/platform/workflow-editor/hooks/useWorkflowEditorLayout';
import useWorkflowIssues from '@/pages/platform/workflow-editor/hooks/useWorkflowIssues';
import useWorkflowIssuesSweep from '@/pages/platform/workflow-editor/hooks/useWorkflowIssuesSweep';
import useWorkflowIssuesValidation from '@/pages/platform/workflow-editor/hooks/useWorkflowIssuesValidation';
import {useWorkflowLayout} from '@/pages/platform/workflow-editor/hooks/useWorkflowLayout';
import {WorkflowEditorCopilotContext} from '@/pages/platform/workflow-editor/providers/workflowEditorCopilotContext';
import {useWorkflowEditor} from '@/pages/platform/workflow-editor/providers/workflowEditorProvider';
import {useWorkflowEditorReadOnly} from '@/pages/platform/workflow-editor/providers/workflowEditorReadOnlyContext';
import {useCopilotEmptyWorkflowHintStore} from '@/pages/platform/workflow-editor/stores/useCopilotEmptyWorkflowHintStore';
import useRightSidebarStore from '@/pages/platform/workflow-editor/stores/useRightSidebarStore';
import useWorkflowEditorStore from '@/pages/platform/workflow-editor/stores/useWorkflowEditorStore';
import useWorkflowIssuesStore from '@/pages/platform/workflow-editor/stores/useWorkflowIssuesStore';
import useCopilotLayoutShifted from '@/shared/components/copilot/hooks/useCopilotLayoutShifted';
import useCopilotWorkflowEditorBinding from '@/shared/components/copilot/hooks/useCopilotWorkflowEditorBinding';
import useCopilotPanelStore from '@/shared/components/copilot/stores/useCopilotPanelStore';
import useCopilotPostTurnRegistry from '@/shared/components/copilot/stores/useCopilotPostTurnRegistry';
import useCopilotStateContributorRegistry from '@/shared/components/copilot/stores/useCopilotStateContributorRegistry';
import {Source, useCopilotStore} from '@/shared/components/copilot/stores/useCopilotStore';
import {ISSUES_SIDEBAR_EXIT_DURATION} from '@/shared/constants';
import {ProjectWorkflowKeys} from '@/shared/queries/automation/projectWorkflows.queries';
import {WorkflowNodeOutputKeys} from '@/shared/queries/platform/workflowNodeOutputs.queries';
import {WorkflowTestConfigurationKeys} from '@/shared/queries/platform/workflowTestConfigurations.queries';
import {CANVAS_KEYS_BLOCKED_ATTRIBUTE} from '@/shared/util/keyboardFocusGuards';
import {useQueryClient} from '@tanstack/react-query';
import {Suspense, lazy, useCallback, useEffect, useMemo, useState} from 'react';
import {useParams} from 'react-router-dom';
import {twMerge} from 'tailwind-merge';
import {useShallow} from 'zustand/shallow';

import SubflowBanner from './components/SubflowBanner';
import WorkflowCodeEditorSheet from './components/WorkflowCodeEditorSheet';
import {
    DataPillPanelSkeleton,
    WorkflowNodesSidebarSkeleton,
    WorkflowRightSidebarSkeleton,
} from './components/WorkflowEditorSkeletons';
import WorkflowOutputsSheet from './components/WorkflowOutputsSheet';
import WorkflowConnectionsSheet from './components/workflow-connections/WorkflowConnectionsSheet';
import {
    buildWorkflowConnectionGroups,
    getWorkflowConnectionsSummary,
} from './components/workflow-connections/utils/workflowConnectionGroups';
import WorkflowInputsSheet from './components/workflow-inputs/WorkflowInputsSheet';
import useDataPillPanelStore from './stores/useDataPillPanelStore';
import useWorkflowDataStore from './stores/useWorkflowDataStore';
import useWorkflowNodeDetailsPanelStore from './stores/useWorkflowNodeDetailsPanelStore';
import {clearAllWorkflowMutations} from './utils/workflowMutationGuard';

const AiAgentTestingPanel = lazy(
    () =>
        import('@/pages/platform/cluster-element-editor/ai-agent-editor/components/ai-agent-testing-panel/AiAgentTestingPanel')
);
const AutomationProjectCodeWorkflowDetail = lazy(
    () => import('@/pages/platform/code-workflow/AutomationProjectCodeWorkflowDetail')
);
const IntegrationCodeWorkflowDetail = lazy(
    () => import('@/pages/platform/code-workflow/IntegrationCodeWorkflowDetail')
);
const ProjectCodeWorkflowDetail = lazy(() => import('@/pages/platform/code-workflow/ProjectCodeWorkflowDetail'));
const WorkflowTestConfigurationDialog = lazy(
    () =>
        import('@/pages/platform/workflow-editor/components/workflow-test-configuration/WorkflowTestConfigurationDialog')
);
const DataPillPanel = lazy(() => import('./components/datapills/DataPillPanel'));
const WorkflowEditor = lazy(() => import('./components/WorkflowEditor'));
const WorkflowIssuesSidebar = lazy(() => import('./components/WorkflowIssuesSidebar'));
const WorkflowRightSidebar = lazy(() => import('./components/WorkflowRightSidebar'));
const WorkflowNodesSidebar = lazy(() => import('./components/WorkflowNodesSidebar'));

const POLYGLOT_CODE_WORKFLOW_LANGUAGES = ['JAVASCRIPT', 'PYTHON', 'RUBY'];

interface WorkflowEditorLayoutProps {
    customCanvasWidth?: number;
    enableUndoRedo?: boolean;
    fitViewOnWorkflowChange?: boolean;
    includeComponents?: string[];
    internalOnlyVisible?: boolean;
    leftSidebarOpen?: boolean;
    onEditSubflowClick?: (workflowUuid: string) => void;
    registerCommands?: boolean;
    runDisabled: boolean;
    showCopilot?: boolean;
    showWorkflowInputs: boolean;
}

const WorkflowEditorLayout = ({
    customCanvasWidth,
    enableUndoRedo,
    fitViewOnWorkflowChange,
    includeComponents,
    internalOnlyVisible = false,
    leftSidebarOpen,
    onEditSubflowClick,
    registerCommands,
    runDisabled,
    showCopilot = true,
    showWorkflowInputs,
}: WorkflowEditorLayoutProps) => {
    const [clusterDialogMounted, setClusterDialogMounted] = useState(false);

    const copilotLayoutShifted = useCopilotLayoutShifted();
    const copilotPanelOpen = useCopilotPanelStore((state) => state.copilotPanelOpen);
    const rightSidebarOpen = useRightSidebarStore((state) => state.rightSidebarOpen);
    const workflow = useWorkflowDataStore((state) => state.workflow);
    const currentNode = useWorkflowNodeDetailsPanelStore((state) => state.currentNode);
    const clusterElementsViewMode = useClusterElementsViewMode();
    const issuesSidebarOpen = useWorkflowIssuesStore((state) => state.issuesSidebarOpen);
    const workflowNodeDetailsPanelOpen = useWorkflowNodeDetailsPanelStore(
        (state) => state.workflowNodeDetailsPanelOpen
    );
    const {
        clusterElementsCanvasOpen,
        setShowWorkflowCodeEditorSheet,
        setShowWorkflowConnectionsSheet,
        setShowWorkflowInputsSheet,
        setShowWorkflowOutputsSheet,
        showWorkflowCodeEditorSheet,
        showWorkflowConnectionsSheet,
        showWorkflowInputsSheet,
        showWorkflowOutputsSheet,
    } = useWorkflowEditorStore(
        useShallow((state) => ({
            clusterElementsCanvasOpen: state.clusterElementsCanvasOpen,
            setShowWorkflowCodeEditorSheet: state.setShowWorkflowCodeEditorSheet,
            setShowWorkflowConnectionsSheet: state.setShowWorkflowConnectionsSheet,
            setShowWorkflowInputsSheet: state.setShowWorkflowInputsSheet,
            setShowWorkflowOutputsSheet: state.setShowWorkflowOutputsSheet,
            showWorkflowCodeEditorSheet: state.showWorkflowCodeEditorSheet,
            showWorkflowConnectionsSheet: state.showWorkflowConnectionsSheet,
            showWorkflowInputsSheet: state.showWorkflowInputsSheet,
            showWorkflowOutputsSheet: state.showWorkflowOutputsSheet,
        }))
    );
    const dataPillPanelOpen = useDataPillPanelStore((state) => state.dataPillPanelOpen);
    const {setTestingPanelOpen, testingPanelOpen} = useClusterElementsCanvasDialogStore(
        useShallow((state) => ({
            setTestingPanelOpen: state.setTestingPanelOpen,
            testingPanelOpen: state.testingPanelOpen,
        }))
    );

    const [showCodeWorkflowTestConfigurationDialog, setShowCodeWorkflowTestConfigurationDialog] = useState(false);

    const {
        componentDefinitions,
        filteredWorkflowNodeOutputs,
        handleComponentsAndFlowControlsClick,
        handleCopilotClick,
        handleWorkflowCodeEditorClick,
        handleWorkflowConnectionsClick,
        handleWorkflowInputsClick,
        handleWorkflowIssuesClick,
        handleWorkflowOutputsClick,
        isWorkflowNodeOutputsPending,
        previousComponentDefinitions,
        taskDispatcherDefinitions,
        testConfigurationDisabled,
        workflowTestConfiguration,
        workflowTestConfigurationLoading,
    } = useWorkflowLayout(includeComponents);

    useWorkflowIssuesSweep();
    useWorkflowIssuesValidation();
    useCopilotBuildModeReadOnlySync();

    const issues = useWorkflowIssues();

    const {
        automationProjectId,
        codeWorkflow,
        codeWorkflowLanguage,
        connectedUserWorkflowUuid,
        invalidateWorkflowQueries,
        updateWorkflowMutation,
    } = useWorkflowEditor();
    const readOnly = useWorkflowEditorReadOnly();
    const {handleClusterElementsCanvasOpenChange, isMainRootClusterElement} = useWorkflowEditorLayout();

    const queryClient = useQueryClient();
    const {integrationId, integrationWorkflowId, projectId, projectWorkflowId} = useParams();

    const isCodeWorkflow = useMemo(
        () =>
            codeWorkflow === true &&
            !!codeWorkflowLanguage &&
            POLYGLOT_CODE_WORKFLOW_LANGUAGES.includes(codeWorkflowLanguage),
        [codeWorkflow, codeWorkflowLanguage]
    );

    const isJavaCodeWorkflow = useMemo(
        () => codeWorkflow === true && codeWorkflowLanguage === 'JAVA',
        [codeWorkflow, codeWorkflowLanguage]
    );

    useCopilotWorkflowEditorBinding(
        connectedUserWorkflowUuid
            ? `connectedUser:${connectedUserWorkflowUuid}`
            : integrationWorkflowId
              ? `integration:${integrationId}:${integrationWorkflowId}`
              : projectWorkflowId
                ? `project:${projectId}:${projectWorkflowId}`
                : undefined
    );

    const handleClosePlayground = useCallback(() => {
        setTestingPanelOpen(false);
    }, [setTestingPanelOpen]);

    const {mounted: rightSidebarMounted, visible: rightSidebarVisible} = useDelayedUnmount(rightSidebarOpen);
    const {mounted: issuesSidebarMounted, visible: issuesSidebarVisible} = useDelayedUnmount(
        issuesSidebarOpen,
        workflowNodeDetailsPanelOpen ? 0 : ISSUES_SIDEBAR_EXIT_DURATION
    );

    const missingConnectionCount = useMemo(
        () =>
            workflowTestConfigurationLoading
                ? 0
                : getWorkflowConnectionsSummary(
                      buildWorkflowConnectionGroups(workflow, workflowTestConfiguration?.connections)
                  ).missingCount,
        [workflow, workflowTestConfiguration?.connections, workflowTestConfigurationLoading]
    );

    useEffect(() => {
        return useCopilotStateContributorRegistry.getState().register(() => {
            const activeWorkflow = useWorkflowDataStore.getState().workflow;
            const activeNode = useWorkflowNodeDetailsPanelStore.getState().currentNode;
            const copilotContext = useCopilotStore.getState().context as {
                workflowExecutionError?: {workflowId?: string};
            };
            const workflowExecutionError = copilotContext.workflowExecutionError;

            return {
                currentSelectedNode: activeNode?.name,
                workflowId: activeWorkflow.id,
                ...(activeWorkflow.id === workflowExecutionError?.workflowId ? {workflowExecutionError} : {}),
            };
        });
    }, []);

    useEffect(() => {
        if (integrationId) {
            return useCopilotPostTurnRegistry.getState().register(Source.WORKFLOW_EDITOR_EMBEDDED, () => {
                if (integrationWorkflowId) {
                    void queryClient.invalidateQueries({
                        queryKey: IntegrationWorkflowKeys.integrationWorkflow(+integrationId, +integrationWorkflowId),
                    });
                }

                void queryClient.invalidateQueries({
                    queryKey: WorkflowTestConfigurationKeys.workflowTestConfigurations,
                });

                void queryClient.invalidateQueries({queryKey: WorkflowNodeOutputKeys.workflowNodeOutputs});
            });
        }

        return useCopilotPostTurnRegistry.getState().register(Source.WORKFLOW_EDITOR, () => {
            void queryClient.invalidateQueries({
                queryKey: ProjectWorkflowKeys.projectWorkflow(+projectId!, +projectWorkflowId!),
            });

            void queryClient.invalidateQueries({queryKey: WorkflowTestConfigurationKeys.workflowTestConfigurations});

            void queryClient.invalidateQueries({queryKey: WorkflowNodeOutputKeys.workflowNodeOutputs});
        });
    }, [integrationId, integrationWorkflowId, projectId, projectWorkflowId, queryClient]);

    useEffect(() => {
        const {setAvailable} = useCopilotEmptyWorkflowHintStore.getState();

        setAvailable(showCopilot);

        return () => setAvailable(false);
    }, [showCopilot]);

    useEffect(() => {
        if (clusterElementsCanvasOpen) {
            setClusterDialogMounted(true);
        } else {
            const timerId = setTimeout(() => setClusterDialogMounted(false), 300);

            return () => clearTimeout(timerId);
        }
    }, [clusterElementsCanvasOpen]);

    useEffect(() => {
        return () => {
            clearAllWorkflowMutations();

            useWorkflowEditorStore.getState().closeWorkflowSheets();
            useWorkflowNodeDetailsPanelStore.getState().clearPendingSaveNodeNames();
            useWorkflowIssuesStore.getState().reset();
        };
    }, []);

    const showRootLevelDetailsPanel =
        !!currentNode?.type &&
        !clusterElementsCanvasOpen &&
        (clusterElementsViewMode === 'box' || !isMainRootClusterElement);

    return (
        <WorkflowEditorCopilotContext.Provider value={showCopilot}>
            <ReactFlowProvider>
                <div
                    className={twMerge(
                        'relative mx-3 mb-3 flex w-full overflow-hidden rounded-lg border border-stroke-neutral-secondary',
                        leftSidebarOpen && 'ml-0',
                        copilotLayoutShifted && 'mr-0'
                    )}
                >
                    <div className="absolute top-2 left-2 z-10 flex flex-col gap-2">
                        <SubflowBanner />
                    </div>

                    {isJavaCodeWorkflow ? (
                        <div className="flex flex-1 items-center justify-center bg-surface-main p-8">
                            <div className="max-w-md text-center text-sm text-content-neutral-secondary">
                                This project&apos;s workflows are defined in a compiled Java artifact. There is no
                                source to edit here — rebuild the JAR and deploy it again to change them.
                            </div>
                        </div>
                    ) : isCodeWorkflow && codeWorkflowLanguage && automationProjectId ? (
                        <Suspense>
                            <AutomationProjectCodeWorkflowDetail
                                automationProjectId={automationProjectId}
                                headerless
                                invalidateWorkflowQueries={invalidateWorkflowQueries}
                                language={codeWorkflowLanguage}
                                onCopilotClick={showCopilot ? handleCopilotClick : undefined}
                                onTestConfigurationClick={() => setShowCodeWorkflowTestConfigurationDialog(true)}
                                testConfigurationDisabled={testConfigurationDisabled}
                                workflowId={workflow.id}
                            />
                        </Suspense>
                    ) : isCodeWorkflow && codeWorkflowLanguage && integrationId ? (
                        <Suspense>
                            <IntegrationCodeWorkflowDetail
                                headerless
                                integrationId={integrationId}
                                invalidateWorkflowQueries={invalidateWorkflowQueries}
                                language={codeWorkflowLanguage}
                                onCopilotClick={showCopilot ? handleCopilotClick : undefined}
                                onTestConfigurationClick={() => setShowCodeWorkflowTestConfigurationDialog(true)}
                                testConfigurationDisabled={testConfigurationDisabled}
                                workflowId={workflow.id}
                            />
                        </Suspense>
                    ) : isCodeWorkflow && codeWorkflowLanguage && projectId ? (
                        <Suspense>
                            <ProjectCodeWorkflowDetail
                                headerless
                                invalidateWorkflowQueries={invalidateWorkflowQueries}
                                language={codeWorkflowLanguage}
                                onCopilotClick={showCopilot ? handleCopilotClick : undefined}
                                onTestConfigurationClick={() => setShowCodeWorkflowTestConfigurationDialog(true)}
                                projectId={projectId}
                                testConfigurationDisabled={testConfigurationDisabled}
                                workflowId={workflow.id}
                            />
                        </Suspense>
                    ) : (
                        componentDefinitions &&
                        taskDispatcherDefinitions && (
                            <Suspense>
                                <WorkflowEditor
                                    componentDefinitions={componentDefinitions}
                                    customCanvasWidth={customCanvasWidth}
                                    enableUndoRedo={enableUndoRedo}
                                    fitViewOnWorkflowChange={fitViewOnWorkflowChange}
                                    leftSidebarOpen={leftSidebarOpen}
                                    registerCommands={registerCommands}
                                    taskDispatcherDefinitions={taskDispatcherDefinitions}
                                />
                            </Suspense>
                        )
                    )}

                    {!isCodeWorkflow &&
                        !readOnly &&
                        rightSidebarMounted &&
                        componentDefinitions &&
                        taskDispatcherDefinitions && (
                            <Suspense fallback={<WorkflowNodesSidebarSkeleton />}>
                                <WorkflowNodesSidebar
                                    data={{
                                        componentDefinitions,
                                        taskDispatcherDefinitions,
                                    }}
                                    visible={rightSidebarVisible}
                                />
                            </Suspense>
                        )}

                    {issuesSidebarMounted && (
                        <Suspense>
                            <WorkflowIssuesSidebar visible={issuesSidebarVisible} />
                        </Suspense>
                    )}

                    {componentDefinitions && taskDispatcherDefinitions && !isCodeWorkflow && (
                        <Suspense
                            fallback={
                                <WorkflowRightSidebarSkeleton itemCount={!showCopilot && !showWorkflowInputs ? 4 : 6} />
                            }
                        >
                            <WorkflowRightSidebar
                                copilotPanelOpen={copilotPanelOpen}
                                issueCount={issues.length}
                                issueSeverity={issues[0]?.severity}
                                issuesSidebarOpen={issuesSidebarOpen}
                                missingConnectionCount={missingConnectionCount}
                                onComponentsAndFlowControlsClick={handleComponentsAndFlowControlsClick}
                                onCopilotClick={handleCopilotClick}
                                onWorkflowCodeEditorClick={handleWorkflowCodeEditorClick}
                                onWorkflowConnectionsClick={handleWorkflowConnectionsClick}
                                onWorkflowInputsClick={handleWorkflowInputsClick}
                                onWorkflowIssuesClick={handleWorkflowIssuesClick}
                                onWorkflowOutputsClick={handleWorkflowOutputsClick}
                                rightSidebarOpen={rightSidebarOpen}
                                showCopilot={showCopilot}
                                showWorkflowInputs={showWorkflowInputs}
                            />
                        </Suspense>
                    )}
                </div>

                {showRootLevelDetailsPanel && (
                    <WorkflowNodeDetailsPanel
                        previousComponentDefinitions={previousComponentDefinitions}
                        updateWorkflowMutation={updateWorkflowMutation!}
                        workflowNodeOutputs={filteredWorkflowNodeOutputs ?? []}
                    />
                )}

                {clusterDialogMounted && (
                    <ClusterElementsCanvasDialog
                        onOpenChange={handleClusterElementsCanvasOpenChange}
                        open={clusterElementsCanvasOpen}
                        previousComponentDefinitions={previousComponentDefinitions}
                        updateWorkflowMutation={updateWorkflowMutation!}
                        workflowNodeOutputs={filteredWorkflowNodeOutputs ?? []}
                    />
                )}

                <WorkflowNodeDeleteDialog />

                {workflow.id && <WorkflowTestChatPanel />}

                {clusterElementsViewMode === 'box' && testingPanelOpen && !clusterElementsCanvasOpen && (
                    <Suspense fallback={null}>
                        <div
                            className={twMerge(
                                'absolute top-[15px] bottom-6 z-10 w-screen max-w-workflow-node-details-panel-width overflow-hidden rounded-lg border border-stroke-neutral-secondary bg-surface-main',
                                copilotLayoutShifted ? 'right-[57px]' : 'right-[69px]'
                            )}
                            {...{[CANVAS_KEYS_BLOCKED_ATTRIBUTE]: ''}}
                        >
                            <AiAgentTestingPanel
                                contentClassName="rounded-none bg-transparent"
                                headerClassName="p-4"
                                onClose={handleClosePlayground}
                                skipIntro
                            />
                        </div>
                    </Suspense>
                )}

                {showRootLevelDetailsPanel && dataPillPanelOpen && (
                    <Suspense fallback={<DataPillPanelSkeleton />}>
                        <DataPillPanel
                            loading={isWorkflowNodeOutputsPending}
                            previousComponentDefinitions={previousComponentDefinitions}
                            workflowNodeOutputs={filteredWorkflowNodeOutputs ?? []}
                        />
                    </Suspense>
                )}

                {showWorkflowConnectionsSheet && (
                    <WorkflowConnectionsSheet
                        onSheetOpenChange={setShowWorkflowConnectionsSheet}
                        sheetOpen={showWorkflowConnectionsSheet}
                        workflow={workflow}
                        workflowTestConfiguration={workflowTestConfiguration}
                        workflowTestConfigurationLoading={workflowTestConfigurationLoading}
                    />
                )}

                {showWorkflowInputsSheet && (
                    <WorkflowInputsSheet
                        internalOnlyVisible={internalOnlyVisible}
                        invalidateWorkflowQueries={invalidateWorkflowQueries!}
                        onSheetOpenChange={setShowWorkflowInputsSheet}
                        sheetOpen={showWorkflowInputsSheet}
                        workflowTestConfiguration={workflowTestConfiguration}
                    />
                )}

                {showWorkflowOutputsSheet && (
                    <WorkflowOutputsSheet
                        onSheetOpenChange={setShowWorkflowOutputsSheet}
                        sheetOpen={showWorkflowOutputsSheet}
                        workflow={workflow}
                    />
                )}

                {showCodeWorkflowTestConfigurationDialog && (
                    <Suspense>
                        <WorkflowTestConfigurationDialog
                            onClose={() => setShowCodeWorkflowTestConfigurationDialog(false)}
                            workflow={workflow}
                            workflowTestConfiguration={workflowTestConfiguration}
                        />
                    </Suspense>
                )}

                {showWorkflowCodeEditorSheet && (
                    <WorkflowCodeEditorSheet
                        invalidateWorkflowQueries={invalidateWorkflowQueries!}
                        onEditSubflowClick={onEditSubflowClick}
                        onSheetOpenClose={setShowWorkflowCodeEditorSheet}
                        runDisabled={runDisabled}
                        sheetOpen={showWorkflowCodeEditorSheet}
                        testConfigurationDisabled={testConfigurationDisabled}
                        workflow={workflow}
                        workflowTestConfiguration={workflowTestConfiguration}
                    />
                )}
            </ReactFlowProvider>
        </WorkflowEditorCopilotContext.Provider>
    );
};

export default WorkflowEditorLayout;
