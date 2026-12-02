import {ButtonGroup} from '@/components/ui/button-group';
import AutomationConfigurationsSheet from '@/ee/pages/embedded/automation/components/automation-editor/components/AutomationConfigurationsSheet';
import AutomationEditorBreadcrumb from '@/ee/pages/embedded/automation/components/automation-editor/components/AutomationEditorBreadcrumb';
import AutomationEditorSettingsMenu from '@/ee/pages/embedded/automation/components/automation-editor/components/AutomationEditorSettingsMenu';
import AutomationEditorWorkflowSelect from '@/ee/pages/embedded/automation/components/automation-editor/components/AutomationEditorWorkflowSelect';
import AutomationProjectVersionHistorySheet from '@/ee/pages/embedded/automation/components/automation-editor/components/AutomationProjectVersionHistorySheet';
import OutputButton from '@/ee/pages/embedded/automation/components/automation-editor/components/OutputButton';
import {useAutomationEditorHeader} from '@/ee/pages/embedded/automation/components/automation-editor/hooks/useAutomationEditorHeader';
import {useRestoreAutomationProjectVersion} from '@/ee/pages/embedded/automation/components/automation-editor/hooks/useRestoreAutomationProjectVersion';
import {useAutomationEditorSidebarStore} from '@/ee/pages/embedded/automation/components/automation-editor/stores/useAutomationEditorSidebarStore';
import {getPathAfterWorkflowDelete} from '@/ee/pages/embedded/automation/components/automation-editor/utils/getPathAfterWorkflowDelete';
import {useCreateAutomationProjectWorkflow} from '@/ee/pages/embedded/automation/hooks/useCreateAutomationProjectWorkflow';
import AutomationDialog, {
    AutomationFormValuesI,
} from '@/ee/pages/embedded/automations/components/automation-dialog/AutomationDialog';
import AutomationProjectConfigurationDialog from '@/ee/pages/embedded/automations/components/automation-project-configuration-dialog/AutomationProjectConfigurationDialog';
import AutomationProjectDialog, {
    AutomationProjectFormValuesI,
} from '@/ee/pages/embedded/automations/components/automation-project-dialog/AutomationProjectDialog';
import ConfigurationsListButton from '@/ee/pages/embedded/shared/ConfigurationsListButton';
import ConfigureButton from '@/ee/pages/embedded/shared/ConfigureButton';
import {useEmbeddedWorkflowViewOnlyNotice} from '@/ee/pages/embedded/shared/hooks/useEmbeddedWorkflowViewOnlyNotice';
import ProjectSkeleton from '@/pages/automation/project/components/project-header/components/ProjectSkeleton';
import DeleteProjectAlertDialog from '@/pages/automation/project/components/project-header/components/settings-menu/components/DeleteProjectAlertDialog';
import CodeWorkflowHeaderActions, {
    CodeWorkflowSaveButton,
} from '@/pages/platform/code-workflow/components/CodeWorkflowHeaderActions';
import useCodeWorkflowHeaderStore from '@/pages/platform/code-workflow/stores/useCodeWorkflowHeaderStore';
import WorkflowActionsButton from '@/pages/platform/workflow-editor/components/WorkflowActionsButton';
import WorkflowViewOnlyBadge from '@/pages/platform/workflow-editor/components/WorkflowViewOnlyBadge';
import {useWorkflowEditorReadOnly} from '@/pages/platform/workflow-editor/providers/workflowEditorReadOnlyContext';
import useWorkflowDataStore from '@/pages/platform/workflow-editor/stores/useWorkflowDataStore';
import useWorkflowEditorStore from '@/pages/platform/workflow-editor/stores/useWorkflowEditorStore';
import DeleteWorkflowAlertDialog from '@/shared/components/DeleteWorkflowAlertDialog';
import LoadingIndicator from '@/shared/components/LoadingIndicator';
import PublishPopover from '@/shared/components/PublishPopover';
import useCopilotCompactHeader from '@/shared/components/copilot/hooks/useCopilotCompactHeader';
import useCopilotLayoutShifted from '@/shared/components/copilot/hooks/useCopilotLayoutShifted';
import {UNION_ENVIRONMENT_ID, useHasEmbeddedScope} from '@/shared/hooks/useHasEmbeddedScope';
import LeftSidebarButton from '@/shared/layout/LeftSidebarButton';
import {
    useAutomationProjectCategoriesQuery,
    useAutomationProjectTagsQuery,
    useDeleteAutomationProjectMutation,
    useDeleteAutomationProjectWorkflowMutation,
    useDuplicateAutomationProjectMutation,
    useDuplicateAutomationProjectWorkflowMutation,
    useUpdateAutomationProjectMutation,
    useUpdateAutomationProjectWorkflowMultipleCopiesAllowedMutation,
    useUpdateAutomationProjectWorkflowPermissionExpressionMutation,
    useUpdateAutomationProjectWorkflowReferencesAllowedMutation,
} from '@/shared/middleware/graphql';
import {WorkflowKeys} from '@/shared/queries/automation/workflows.queries';
import {UpdateWorkflowMutationType} from '@/shared/types';
import {onlineManager, useIsMutating, useQueryClient} from '@tanstack/react-query';
import {RefObject, useState, useSyncExternalStore} from 'react';
import {PanelImperativeHandle} from 'react-resizable-panels';
import {useNavigate} from 'react-router-dom';
import {twMerge} from 'tailwind-merge';
import {useShallow} from 'zustand/react/shallow';

const getOnlineStatus = () => onlineManager.isOnline();

const subscribeToOnlineStatus = (onOnlineStatusChange: () => void) => onlineManager.subscribe(onOnlineStatusChange);

interface AutomationEditorHeaderProps {
    bottomResizablePanelRef: RefObject<PanelImperativeHandle | null>;
    chatTrigger?: boolean;
    currentWorkflowId: string;
    projectId: string;
    runDisabled: boolean;
    updateWorkflowMutation: UpdateWorkflowMutationType;
}

const AutomationEditorHeader = ({
    bottomResizablePanelRef,
    chatTrigger,
    currentWorkflowId,
    projectId,
    runDisabled,
    updateWorkflowMutation,
}: AutomationEditorHeaderProps) => {
    const [showConfigurationDialog, setShowConfigurationDialog] = useState(false);
    const [showConfigurationsSheet, setShowConfigurationsSheet] = useState(false);
    const [showCreateWorkflowDialog, setShowCreateWorkflowDialog] = useState(false);
    const [showProjectDeleteAlert, setShowProjectDeleteAlert] = useState(false);
    const [showProjectEditDialog, setShowProjectEditDialog] = useState(false);
    const [showProjectVersionHistorySheet, setShowProjectVersionHistorySheet] = useState(false);
    const [showWorkflowDeleteAlert, setShowWorkflowDeleteAlert] = useState(false);
    const [showWorkflowEditDialog, setShowWorkflowEditDialog] = useState(false);

    const {leftSidebarOpen, setLeftSidebarOpen} = useAutomationEditorSidebarStore(
        useShallow((state) => ({
            leftSidebarOpen: state.leftSidebarOpen,
            setLeftSidebarOpen: state.setLeftSidebarOpen,
        }))
    );
    const {workflowIsRunning} = useWorkflowEditorStore(
        useShallow((state) => ({
            workflowIsRunning: state.workflowIsRunning,
        }))
    );
    const workflow = useWorkflowDataStore((state) => state.workflow);
    const {codeWorkflowDirty, codeWorkflowSaving} = useCodeWorkflowHeaderStore(
        useShallow((state) => ({
            codeWorkflowDirty: state.dirty,
            codeWorkflowSaving: state.saving,
        }))
    );

    const copilotLayoutShifted = useCopilotLayoutShifted();

    useCopilotCompactHeader();
    const isOnline = useSyncExternalStore(subscribeToOnlineStatus, getOnlineStatus);
    const isSaving = useIsMutating();
    const readOnly = useWorkflowEditorReadOnly();
    const viewOnlyNoticeVisible = useEmbeddedWorkflowViewOnlyNotice();
    const canManageSettings = useHasEmbeddedScope('INTEGRATION_SETTINGS', UNION_ENVIRONMENT_ID);
    const canEditWorkflowOnUnion = useHasEmbeddedScope('WORKFLOW_EDIT', UNION_ENVIRONMENT_ID);
    const canPublishScope = useHasEmbeddedScope('INTEGRATION_PUBLISH', UNION_ENVIRONMENT_ID);
    const navigate = useNavigate();
    const queryClient = useQueryClient();

    const {
        handleProjectValueChange,
        handlePublishProjectSubmit,
        handleRunClick,
        handleShowOutputClick,
        handleStopClick,
        handleWorkflowValueChange,
        hasUnpublishedChanges,
        project,
        projects,
        publishProjectMutationIsPending,
    } = useAutomationEditorHeader({
        bottomResizablePanelRef,
        projectId,
    });

    const {createWorkflow, handleWorkflowFileChange, workflowFileInputRef} = useCreateAutomationProjectWorkflow({
        bottomResizablePanelRef,
        projectId: project?.id,
    });

    const {handleRestoreProjectVersion, restoreProjectVersionPending} = useRestoreAutomationProjectVersion({
        currentWorkflowUuid: currentWorkflowId,
        projectId: project?.id,
    });

    const {data: categoriesData} = useAutomationProjectCategoriesQuery();
    const {data: tagsData} = useAutomationProjectTagsQuery();

    const categories = categoriesData?.automationProjectCategories;
    const tags = tagsData?.automationProjectTags;

    const deleteWorkflowMutation = useDeleteAutomationProjectWorkflowMutation();
    const deleteProjectMutation = useDeleteAutomationProjectMutation();
    const duplicateWorkflowMutation = useDuplicateAutomationProjectWorkflowMutation();
    const duplicateProjectMutation = useDuplicateAutomationProjectMutation();
    const updateProjectMutation = useUpdateAutomationProjectMutation();
    const updateWorkflowMultipleCopiesAllowedMutation =
        useUpdateAutomationProjectWorkflowMultipleCopiesAllowedMutation();
    const updateWorkflowPermissionExpressionMutation = useUpdateAutomationProjectWorkflowPermissionExpressionMutation();
    const updateWorkflowReferencesAllowedMutation = useUpdateAutomationProjectWorkflowReferencesAllowedMutation();

    const currentWorkflowTemplate = project?.workflowTemplates.find(
        (workflowTemplate) => workflowTemplate.workflowUuid === currentWorkflowId
    );

    const loadingIndicator = (isSaving > 0 || !isOnline) && (
        <LoadingIndicator className="shrink-0" isFetching={isSaving} isOnline={isOnline} showLabel />
    );

    const handleDuplicateWorkflowClick = () => {
        duplicateWorkflowMutation.mutate(
            {workflowUuid: currentWorkflowId},
            {
                onSuccess: (data) => {
                    void queryClient.invalidateQueries({queryKey: ['automationProjects']});

                    void navigate('/embedded/automations/' + data.duplicateAutomationProjectWorkflow + '/editor');
                },
            }
        );
    };

    const handleDuplicateProjectClick = () => {
        if (!project?.id) {
            return;
        }

        duplicateProjectMutation.mutate(
            {id: project.id},
            {
                onSuccess: async () => {
                    await navigate('/embedded/automations');

                    void queryClient.invalidateQueries({queryKey: ['automationProjects']});
                },
            }
        );
    };

    const handleCreateWorkflowSubmit = (values: AutomationFormValuesI) => {
        createWorkflow(values);

        setShowCreateWorkflowDialog(false);
    };

    const handleProjectHistoryClick = () => {
        setShowProjectVersionHistorySheet(true);
    };

    const handleEditWorkflowClick = () => {
        setShowWorkflowEditDialog(true);
    };

    const parseWorkflowDefinition = (): Record<string, unknown> => {
        try {
            return JSON.parse(workflow.definition ?? '{}') as Record<string, unknown>;
        } catch {
            return {};
        }
    };

    const handleEditWorkflowSubmit = (values: AutomationFormValuesI) => {
        if (!workflow.id) {
            return;
        }

        const existingDefinition = parseWorkflowDefinition();

        updateWorkflowMutation.mutate(
            {
                id: workflow.id,
                workflow: {
                    definition: JSON.stringify({
                        ...existingDefinition,
                        description: values.description,
                        label: values.label,
                    }),
                    version: workflow.version,
                },
            },
            {
                onSuccess: () => {
                    void queryClient.invalidateQueries({queryKey: WorkflowKeys.workflow(workflow.id!)});

                    if (!canManageSettings) {
                        void queryClient.invalidateQueries({queryKey: ['automationProjects']});

                        setShowWorkflowEditDialog(false);

                        return;
                    }

                    updateWorkflowPermissionExpressionMutation.mutate(
                        {permissionExpression: values.permissionExpression, workflowUuid: currentWorkflowId},
                        {
                            onSuccess: () => {
                                const finishEdit = () => {
                                    void queryClient.invalidateQueries({queryKey: ['automationProjects']});

                                    setShowWorkflowEditDialog(false);
                                };

                                const saveReferencesAllowed = () => {
                                    if (
                                        values.referencesAllowed ===
                                        (currentWorkflowTemplate?.referencesAllowed ?? true)
                                    ) {
                                        finishEdit();

                                        return;
                                    }

                                    updateWorkflowReferencesAllowedMutation.mutate(
                                        {
                                            referencesAllowed: values.referencesAllowed,
                                            workflowUuid: currentWorkflowId,
                                        },
                                        {onSuccess: finishEdit}
                                    );
                                };

                                if (
                                    values.multipleCopiesAllowed ===
                                    (currentWorkflowTemplate?.multipleCopiesAllowed ?? false)
                                ) {
                                    saveReferencesAllowed();

                                    return;
                                }

                                updateWorkflowMultipleCopiesAllowedMutation.mutate(
                                    {
                                        multipleCopiesAllowed: values.multipleCopiesAllowed,
                                        workflowUuid: currentWorkflowId,
                                    },
                                    {onSuccess: saveReferencesAllowed}
                                );
                            },
                        }
                    );
                },
            }
        );
    };

    const handleExportWorkflowClick = () => {
        window.location.href = '/api/automation/internal/workflows/' + workflow.id + '/export';
    };

    const handleDeleteWorkflowClick = () => {
        setShowWorkflowDeleteAlert(true);
    };

    const handleConfirmDeleteWorkflow = () => {
        deleteWorkflowMutation.mutate(
            {workflowUuid: currentWorkflowId},
            {
                onSuccess: () => {
                    void queryClient.invalidateQueries({queryKey: ['automationProjects']});

                    void navigate(getPathAfterWorkflowDelete(project?.workflowTemplates ?? [], currentWorkflowId));
                },
            }
        );
    };

    const handleEditProjectClick = () => {
        setShowProjectEditDialog(true);
    };

    const handleEditProjectSubmit = (values: AutomationProjectFormValuesI) => {
        if (!project?.id) {
            return;
        }

        updateProjectMutation.mutate(
            {
                category: values.category || undefined,
                description: values.description || undefined,
                id: project.id,
                name: values.name,
                permissionExpression: values.permissionExpression,
                tags: values.tags,
            },
            {
                onSuccess: () => {
                    void queryClient.invalidateQueries({queryKey: ['automationProjects']});
                    void queryClient.invalidateQueries({queryKey: ['automationProjectCategories']});
                    void queryClient.invalidateQueries({queryKey: ['automationProjectCodeWorkflowSource']});
                    void queryClient.invalidateQueries({queryKey: ['automationProjectTags']});

                    setShowProjectEditDialog(false);
                },
            }
        );
    };

    const handleExportProjectClick = () => {
        window.location.href = '/api/automation/internal/projects/' + project?.id + '/export';
    };

    const handleDeleteProjectClick = () => {
        setShowProjectDeleteAlert(true);
    };

    const handleConfirmDeleteProject = () => {
        if (!project?.id) {
            return;
        }

        deleteProjectMutation.mutate(
            {id: project.id},
            {
                onSettled: () => {
                    setShowProjectDeleteAlert(false);
                },
                onSuccess: async () => {
                    await navigate('/embedded/automations');

                    void queryClient.invalidateQueries({queryKey: ['automationProjects']});
                },
            }
        );
    };

    if (!project) {
        return <ProjectSkeleton />;
    }

    return (
        <header
            className={twMerge(
                'flex items-center justify-between bg-surface-main px-3 py-2.5 transition-[padding] duration-300 ease-in-out',
                leftSidebarOpen && 'pr-3 pl-0',
                copilotLayoutShifted && 'pr-0'
            )}
        >
            <div className="flex min-w-0 items-center gap-2">
                <LeftSidebarButton
                    onLeftSidebarOpenClick={() => setLeftSidebarOpen(!leftSidebarOpen)}
                    tooltip="See projects"
                />

                <AutomationEditorBreadcrumb
                    itemSelect={
                        <AutomationEditorWorkflowSelect
                            currentWorkflowId={currentWorkflowId}
                            onValueChange={handleWorkflowValueChange}
                            workflows={project.workflowTemplates}
                        />
                    }
                    onProjectValueChange={handleProjectValueChange}
                    project={project}
                    projects={projects}
                />

                {loadingIndicator}

                {readOnly && viewOnlyNoticeVisible && <WorkflowViewOnlyBadge />}
            </div>

            <div className="flex items-center gap-1">
                {project.codeWorkflowProject && <CodeWorkflowHeaderActions />}

                <WorkflowActionsButton
                    chatTrigger={chatTrigger ?? false}
                    leadingAction={project.codeWorkflowProject ? <CodeWorkflowSaveButton /> : undefined}
                    onRunClick={handleRunClick}
                    onStopClick={handleStopClick}
                    readOnly={readOnly}
                    runDisabled={runDisabled}
                    workflowIsRunning={workflowIsRunning}
                />

                <ButtonGroup>
                    {canEditWorkflowOnUnion && canPublishScope && (
                        <PublishPopover
                            disabled={
                                project.codeWorkflowProject
                                    ? codeWorkflowDirty || codeWorkflowSaving || !project.codeWorkflowDraftPublishable
                                    : !hasUnpublishedChanges
                            }
                            isPending={publishProjectMutationIsPending}
                            onPublishSubmit={handlePublishProjectSubmit}
                            title="Publish Project"
                            tooltip="Publish the project"
                        />
                    )}

                    <ConfigureButton
                        disabledReason={project.published ? undefined : 'Publish the project before configuring it.'}
                        onClick={() => setShowConfigurationDialog(true)}
                    />

                    <ConfigurationsListButton
                        label="Automation Configurations"
                        onClick={() => setShowConfigurationsSheet(true)}
                    />
                </ButtonGroup>

                <OutputButton onShowOutputClick={handleShowOutputClick} />

                <AutomationEditorSettingsMenu
                    codeWorkflowProject={project.codeWorkflowProject}
                    onDeleteProjectClick={handleDeleteProjectClick}
                    onDeleteWorkflowClick={handleDeleteWorkflowClick}
                    onDuplicateProjectClick={handleDuplicateProjectClick}
                    onDuplicateWorkflowClick={handleDuplicateWorkflowClick}
                    onEditProjectClick={handleEditProjectClick}
                    onEditWorkflowClick={handleEditWorkflowClick}
                    onExportProjectClick={handleExportProjectClick}
                    onExportWorkflowClick={handleExportWorkflowClick}
                    onImportWorkflowClick={() => workflowFileInputRef.current?.click()}
                    onNewWorkflowClick={() => setShowCreateWorkflowDialog(true)}
                    onProjectHistoryClick={handleProjectHistoryClick}
                />
            </div>

            <input
                accept=".json,.yaml,.yml"
                aria-label="Import workflow file"
                className="hidden"
                onChange={handleWorkflowFileChange}
                ref={workflowFileInputRef}
                type="file"
            />

            {showConfigurationDialog && (
                <AutomationProjectConfigurationDialog
                    onClose={() => setShowConfigurationDialog(false)}
                    onSuccess={() => setShowConfigurationsSheet(true)}
                    project={project}
                    showTabs
                />
            )}

            {showConfigurationsSheet && (
                <AutomationConfigurationsSheet
                    onSheetOpenChange={(open) => !open && setShowConfigurationsSheet(false)}
                    project={project}
                    sheetOpen
                />
            )}

            {showCreateWorkflowDialog && (
                <AutomationDialog
                    onClose={() => setShowCreateWorkflowDialog(false)}
                    onSubmit={handleCreateWorkflowSubmit}
                />
            )}

            {showWorkflowEditDialog && (
                <AutomationDialog
                    onClose={() => setShowWorkflowEditDialog(false)}
                    onSubmit={handleEditWorkflowSubmit}
                    showMultipleCopiesAllowed
                    showReferencesAllowed
                    workflow={{
                        description: workflow.description,
                        label: workflow.label,
                        multipleCopiesAllowed: currentWorkflowTemplate?.multipleCopiesAllowed,
                        permissionExpression: currentWorkflowTemplate?.permissionExpression,
                        referencesAllowed: currentWorkflowTemplate?.referencesAllowed,
                    }}
                />
            )}

            {showProjectEditDialog && (
                <AutomationProjectDialog
                    categories={categories}
                    onClose={() => setShowProjectEditDialog(false)}
                    onSubmit={handleEditProjectSubmit}
                    project={project}
                    tags={tags}
                />
            )}

            {showWorkflowDeleteAlert && (
                <DeleteWorkflowAlertDialog
                    onClose={() => setShowWorkflowDeleteAlert(false)}
                    onDelete={() => {
                        handleConfirmDeleteWorkflow();

                        setShowWorkflowDeleteAlert(false);
                    }}
                />
            )}

            {showProjectDeleteAlert && (
                <DeleteProjectAlertDialog
                    isPending={deleteProjectMutation.isPending}
                    onClose={() => setShowProjectDeleteAlert(false)}
                    onDelete={handleConfirmDeleteProject}
                />
            )}

            {project && (
                <AutomationProjectVersionHistorySheet
                    onClose={() => setShowProjectVersionHistorySheet(false)}
                    onRestoreProjectVersion={handleRestoreProjectVersion}
                    open={showProjectVersionHistorySheet}
                    projectId={project.id}
                    restoreProjectVersionPending={restoreProjectVersionPending}
                    unpublishedChanges={project.unpublishedChanges}
                />
            )}
        </header>
    );
};

export default AutomationEditorHeader;
