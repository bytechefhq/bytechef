import {ButtonGroup} from '@/components/ui/button-group';
import ProjectAppPublishReview, {
    SOURCE_REVIEW_POPOVER_CLASS_NAME,
} from '@/pages/automation/apps/components/ProjectAppPublishReview';
import useProjectAppPublishReview from '@/pages/automation/apps/hooks/useProjectAppPublishReview';
import useOpenSavedProjectDeployment from '@/pages/automation/project-deployments/hooks/useOpenSavedProjectDeployment';
import ProjectDeploymentsSheet from '@/pages/automation/project/components/ProjectDeploymentsSheet';
import DeployButton from '@/pages/automation/project/components/project-header/components/DeployButton';
import OutputPanelButton from '@/pages/automation/project/components/project-header/components/OutputButton';
import ProjectBreadcrumb from '@/pages/automation/project/components/project-header/components/ProjectBreadcrumb';
import ProjectBreadcrumbSkeleton from '@/pages/automation/project/components/project-header/components/ProjectBreadcrumbSkeleton';
import ProjectDeploymentsButton from '@/pages/automation/project/components/project-header/components/ProjectDeploymentsButton';
import ProjectItemSelect from '@/pages/automation/project/components/project-header/components/ProjectItemSelect';
import ProjectReadOnlyBreadcrumb from '@/pages/automation/project/components/project-header/components/ProjectReadOnlyBreadcrumb';
import ProjectSkeleton from '@/pages/automation/project/components/project-header/components/ProjectSkeleton';
import SettingsMenu from '@/pages/automation/project/components/project-header/components/settings-menu/SettingsMenu';
import {useProjectHeader} from '@/pages/automation/project/components/project-header/hooks/useProjectHeader';
import useProjectPublishPermission from '@/pages/automation/project/components/project-header/hooks/useProjectPublishPermission';
import {useProjectWorkflowViewOnlyNotice} from '@/pages/automation/project/hooks/useProjectWorkflowViewOnlyNotice';
import useProjectHeaderDialogsStore from '@/pages/automation/project/stores/useProjectHeaderDialogsStore';
import useProjectsLeftSidebarStore from '@/pages/automation/project/stores/useProjectsLeftSidebarStore';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import CodeWorkflowHeaderActions, {
    CodeWorkflowSaveButton,
} from '@/pages/platform/code-workflow/components/CodeWorkflowHeaderActions';
import WorkflowActionsButton from '@/pages/platform/workflow-editor/components/WorkflowActionsButton';
import WorkflowViewOnlyBadge from '@/pages/platform/workflow-editor/components/WorkflowViewOnlyBadge';
import {useWorkflowEditorReadOnly} from '@/pages/platform/workflow-editor/providers/workflowEditorReadOnlyContext';
import useWorkflowDataStore from '@/pages/platform/workflow-editor/stores/useWorkflowDataStore';
import useWorkflowEditorStore from '@/pages/platform/workflow-editor/stores/useWorkflowEditorStore';
import {COMMAND_SHORTCUTS} from '@/shared/command-bar/commandShortcuts';
import {type CommandType} from '@/shared/command-bar/types';
import {useRegisterCommands} from '@/shared/command-bar/useRegisterCommands';
import PublishPopover from '@/shared/components/PublishPopover';
import SavingIndicator from '@/shared/components/SavingIndicator';
import useCopilotCompactHeader from '@/shared/components/copilot/hooks/useCopilotCompactHeader';
import useCopilotLayoutShifted from '@/shared/components/copilot/hooks/useCopilotLayoutShifted';
import {useHasWorkspaceScope} from '@/shared/hooks/useHasWorkspaceScope';
import LeftSidebarButton from '@/shared/layout/LeftSidebarButton';
import {UpdateWorkflowMutationType} from '@/shared/types';
import {PlayIcon} from 'lucide-react';
import {ReactNode, RefObject, useEffect, useMemo, useRef} from 'react';
import {PanelImperativeHandle} from 'react-resizable-panels';
import {twMerge} from 'tailwind-merge';
import {useShallow} from 'zustand/react/shallow';

interface ProjectHeaderProps {
    bottomResizablePanelRef: RefObject<PanelImperativeHandle | null>;
    chatTrigger?: boolean;
    codeWorkflow?: boolean;
    embedded?: boolean;
    projectId: number;
    projectWorkflowId: number;
    runDisabled: boolean;
    trailingAction?: ReactNode;
    updateWorkflowMutation: UpdateWorkflowMutationType;
}

const ProjectHeader = ({
    bottomResizablePanelRef,
    chatTrigger,
    codeWorkflow,
    embedded,
    projectId,
    projectWorkflowId,
    runDisabled,
    trailingAction,
    updateWorkflowMutation,
}: ProjectHeaderProps) => {
    const handleRunClickRef = useRef<(() => void) | undefined>(undefined);

    const copilotLayoutShifted = useCopilotLayoutShifted();

    useCopilotCompactHeader();
    const {projectLeftSidebarOpen, setProjectLeftSidebarOpen} = useProjectsLeftSidebarStore(
        useShallow((state) => ({
            projectLeftSidebarOpen: state.projectLeftSidebarOpen,
            setProjectLeftSidebarOpen: state.setProjectLeftSidebarOpen,
        }))
    );
    const {
        deployDialogOpen,
        deploymentsSheetState: projectDeploymentsSheetState,
        publishPopoverOpen,
        setDeployDialogOpen,
        setDeploymentsSheetState: setProjectDeploymentsSheetState,
        setPublishPopoverOpen,
    } = useProjectHeaderDialogsStore(
        useShallow((state) => ({
            deployDialogOpen: state.deployDialogOpen,
            deploymentsSheetState: state.deploymentsSheetState,
            publishPopoverOpen: state.publishPopoverOpen,
            setDeployDialogOpen: state.setDeployDialogOpen,
            setDeploymentsSheetState: state.setDeploymentsSheetState,
            setPublishPopoverOpen: state.setPublishPopoverOpen,
        }))
    );
    const {workflowIsRunning} = useWorkflowEditorStore(
        useShallow((state) => ({
            workflowIsRunning: state.workflowIsRunning,
        }))
    );
    const {isBorrowedByReadOnlyCanvas, workflow} = useWorkflowDataStore(
        useShallow((state) => ({
            isBorrowedByReadOnlyCanvas: state.isBorrowedByReadOnlyCanvas,
            workflow: state.workflow,
        }))
    );
    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const canViewDeployments = useHasWorkspaceScope(currentWorkspaceId, 'DEPLOYMENT_VIEW');

    const openSavedProjectDeployment = useOpenSavedProjectDeployment({
        onDevelopmentDeploymentSaved: (projectDeploymentId) =>
            setProjectDeploymentsSheetState({expandedProjectDeploymentId: projectDeploymentId}),
        projectId,
    });

    const readOnly = useWorkflowEditorReadOnly();
    const viewOnlyNoticeVisible = useProjectWorkflowViewOnlyNotice();
    const {
        firstAppPaths,
        handleProjectValueChange,
        handleProjectWorkflowValueChange,
        handlePublishProjectSubmit,
        handleRunClick,
        handleShowOutputClick,
        handleStopClick,
        hasUnpublishedChanges,
        project,
        projectWorkflows,
        publishProjectMutationIsPending,
        workspaceProjects,
    } = useProjectHeader({
        bottomResizablePanelRef,
        chatTrigger,
        projectId,
    });
    const {canPublishProject, disabledTooltip: publishDisabledTooltip} = useProjectPublishPermission();
    const {
        acknowledgedContentKeys,
        acknowledgedUnreadKeys,
        blocked,
        handlePublishError,
        reviewFailed,
        reviews,
        toggleContentKey,
        unreadSources,
    } = useProjectAppPublishReview(projectId, publishPopoverOpen);

    handleRunClickRef.current = handleRunClick;

    const canRunTest =
        !embedded && !readOnly && !!project && !runDisabled && !workflowIsRunning && !isBorrowedByReadOnlyCanvas;

    const testCommands = useMemo<CommandType[]>(
        () =>
            canRunTest
                ? [
                      {
                          actions: [
                              {
                                  run: () => {
                                      if (!useWorkflowDataStore.getState().isBorrowedByReadOnlyCanvas) {
                                          handleRunClickRef.current?.();
                                      }
                                  },
                                  type: 'callback',
                              },
                          ],
                          group: 'Workflow Editor',
                          icon: PlayIcon,
                          id: 'workflowEditor.runTest',
                          shortcut: COMMAND_SHORTCUTS['workflowEditor.runTest'],
                          title: chatTrigger ? 'Open test chat' : 'Test workflow',
                      },
                  ]
                : [],
        [canRunTest, chatTrigger]
    );

    useRegisterCommands(testCommands);

    useEffect(
        () => () => {
            setDeployDialogOpen(false);
            setProjectDeploymentsSheetState(undefined);
            setPublishPopoverOpen(false);
        },
        [projectId, projectWorkflowId, setDeployDialogOpen, setProjectDeploymentsSheetState, setPublishPopoverOpen]
    );

    if (!project) {
        return <ProjectSkeleton />;
    }

    return (
        <header
            className={twMerge(
                'flex items-center justify-between bg-surface-main px-3 py-2.5 transition-[padding] duration-300 ease-in-out',
                !embedded && projectLeftSidebarOpen && 'pr-3 pl-0',
                !embedded && copilotLayoutShifted && 'pr-0'
            )}
        >
            <div className={twMerge('flex min-w-0 items-center gap-2', embedded && 'flex-1')}>
                {embedded && <ProjectReadOnlyBreadcrumb itemLabel={workflow.label} project={project} />}

                {!embedded && (
                    <>
                        <LeftSidebarButton
                            onLeftSidebarOpenClick={() => setProjectLeftSidebarOpen(!projectLeftSidebarOpen)}
                            tooltip="See projects"
                        />

                        {projectWorkflows ? (
                            <ProjectBreadcrumb
                                firstAppPaths={firstAppPaths}
                                itemSelect={
                                    <ProjectItemSelect
                                        currentLabel={workflow?.label}
                                        currentProjectWorkflowId={projectWorkflowId}
                                        onWorkflowValueChange={handleProjectWorkflowValueChange}
                                        projectId={project.id!}
                                        projectWorkflows={projectWorkflows}
                                    />
                                }
                                onProjectValueChange={handleProjectValueChange}
                                project={project}
                                projects={workspaceProjects}
                            />
                        ) : (
                            <ProjectBreadcrumbSkeleton />
                        )}
                    </>
                )}

                <SavingIndicator />

                {readOnly && viewOnlyNoticeVisible && <WorkflowViewOnlyBadge />}
            </div>

            <div className="flex shrink-0 items-center gap-1">
                <OutputPanelButton onShowOutputClick={handleShowOutputClick} />

                {codeWorkflow && <CodeWorkflowHeaderActions />}

                <WorkflowActionsButton
                    chatTrigger={chatTrigger ?? false}
                    leadingAction={codeWorkflow ? <CodeWorkflowSaveButton /> : undefined}
                    onRunClick={handleRunClick}
                    onStopClick={handleStopClick}
                    readOnly={readOnly}
                    runDisabled={runDisabled}
                    workflowIsRunning={workflowIsRunning}
                />

                <ButtonGroup>
                    <PublishPopover
                        contentClassName={unreadSources && SOURCE_REVIEW_POPOVER_CLASS_NAME}
                        disabled={!canPublishProject || !hasUnpublishedChanges}
                        disabledTooltip={publishDisabledTooltip}
                        isPending={publishProjectMutationIsPending}
                        onOpenChange={setPublishPopoverOpen}
                        onPublishSubmit={({description, onSuccess}) =>
                            handlePublishProjectSubmit({
                                acknowledgedContentKeys,
                                acknowledgedUnreadKeys,
                                description,
                                onError: (error) => void handlePublishError(error),
                                onSuccess,
                            })
                        }
                        open={publishPopoverOpen}
                        submitDisabled={blocked}
                        title="Publish Project"
                        tooltip="Publish the project"
                    >
                        <ProjectAppPublishReview
                            acknowledgedContentKeys={acknowledgedContentKeys}
                            onContentKeyChange={toggleContentKey}
                            reviewFailed={reviewFailed}
                            reviews={reviews}
                            unreadSources={unreadSources}
                        />
                    </PublishPopover>

                    <DeployButton
                        onDeploymentSaved={openSavedProjectDeployment}
                        onOpenChange={setDeployDialogOpen}
                        open={deployDialogOpen}
                        project={project}
                    />

                    {canViewDeployments && (
                        <ProjectDeploymentsButton onClick={() => setProjectDeploymentsSheetState({})} />
                    )}
                </ButtonGroup>

                {!embedded && (
                    <SettingsMenu
                        bottomResizablePanelRef={bottomResizablePanelRef}
                        project={project}
                        updateWorkflowMutation={updateWorkflowMutation}
                        workflow={workflow}
                    />
                )}

                {trailingAction}
            </div>

            {canViewDeployments && projectDeploymentsSheetState && (
                <ProjectDeploymentsSheet
                    expandedProjectDeploymentId={projectDeploymentsSheetState.expandedProjectDeploymentId}
                    onSheetOpenChange={(open) => !open && setProjectDeploymentsSheetState(undefined)}
                    project={project}
                    sheetOpen
                />
            )}
        </header>
    );
};

export default ProjectHeader;
