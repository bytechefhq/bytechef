import Button from '@/components/Button/Button';
import {DropdownMenu, DropdownMenuContent, DropdownMenuTrigger} from '@/components/DropdownMenu/DropdownMenu';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {Tabs, TabsContent, TabsList, TabsTrigger} from '@/components/ui/tabs';
import {ProjectShareDialog} from '@/pages/automation/project/components/ProjectShareDialog';
import ProjectVersionHistorySheet from '@/pages/automation/project/components/ProjectVersionHistorySheet';
import {WorkflowShareDialog} from '@/pages/automation/project/components/WorkflowShareDialog';
import DeleteProjectAlertDialog from '@/pages/automation/project/components/project-header/components/settings-menu/components/DeleteProjectAlertDialog';
import ProjectTabButtons from '@/pages/automation/project/components/project-header/components/settings-menu/components/ProjectTabButtons/ProjectTabButtons';
import WorkflowTabButtons from '@/pages/automation/project/components/project-header/components/settings-menu/components/WorkflowTabButtons';
import {useSettingsMenu} from '@/pages/automation/project/components/project-header/components/settings-menu/hooks/useSettingsMenu';
import {useCreateProjectWorkflow} from '@/pages/automation/project/hooks/useCreateProjectWorkflow';
import {useImportProjectWorkflow} from '@/pages/automation/project/hooks/useImportProjectWorkflow';
import ProjectDialog from '@/pages/automation/projects/components/ProjectDialog';
import useWorkflowEditorStore from '@/pages/platform/workflow-editor/stores/useWorkflowEditorStore';
import DeleteWorkflowAlertDialog from '@/shared/components/DeleteWorkflowAlertDialog';
import WorkflowDialog from '@/shared/components/workflow/WorkflowDialog';
import EEVersion from '@/shared/edition/EEVersion';
import {Project, Workflow} from '@/shared/middleware/automation/configuration';
import {OrganizationTemplateType} from '@/shared/middleware/graphql';
import {ProjectWorkflowKeys} from '@/shared/queries/automation/projectWorkflows.queries';
import {useGetWorkflowQuery} from '@/shared/queries/automation/workflows.queries';
import {UpdateWorkflowMutationType} from '@/shared/types';
import {useQueryClient} from '@tanstack/react-query';
import {LoaderCircleIcon, SettingsIcon} from 'lucide-react';
import {ReactNode, RefObject, Suspense, lazy, useEffect, useState} from 'react';
import {PanelImperativeHandle} from 'react-resizable-panels';
import {useNavigate} from 'react-router-dom';
import {useShallow} from 'zustand/react/shallow';

export interface SettingsMenuFirstTabProps {
    ariaLabel: string;
    content: () => ReactNode;
    label: string;
    value: string;
}

interface ProjectHeaderSettingsMenuProps {
    bottomResizablePanelRef?: RefObject<PanelImperativeHandle | null>;
    firstTab?: SettingsMenuFirstTabProps;
    project: Project;
    updateWorkflowMutation?: UpdateWorkflowMutationType;
    workflow?: Workflow;
}

const OrganizationTemplatePublishDialog = lazy(
    () => import('@/ee/pages/automation/project/components/OrganizationTemplatePublishDialog')
);

const ProjectGitConfigurationDialog = lazy(
    () => import('@/ee/pages/automation/project/components/ProjectGitConfigurationDialog')
);

const SettingsMenu = ({
    bottomResizablePanelRef,
    firstTab,
    project,
    updateWorkflowMutation,
    workflow,
}: ProjectHeaderSettingsMenuProps) => {
    const [openDropdownMenu, setOpenDropdownMenu] = useState(false);
    const [showCreateWorkflowDialog, setShowCreateWorkflowDialog] = useState(false);
    const [showDeleteProjectAlertDialog, setShowDeleteProjectAlertDialog] = useState(false);
    const [showDeleteWorkflowAlertDialog, setShowDeleteWorkflowAlertDialog] = useState(false);
    const [showEditProjectDialog, setShowEditProjectDialog] = useState(false);
    const [showProjectGitConfigurationDialog, setShowProjectGitConfigurationDialog] = useState(false);
    const [showProjectOrganizationTemplateDialog, setShowProjectOrganizationTemplateDialog] = useState(false);
    const [showProjectShareDialog, setShowProjectShareDialog] = useState(false);
    const [showProjectVersionHistorySheet, setShowProjectVersionHistorySheet] = useState(false);
    const [showWorkflowOrganizationTemplateDialog, setShowWorkflowOrganizationTemplateDialog] = useState(false);
    const [showWorkflowShareDialog, setShowWorkflowShareDialog] = useState(false);

    const {setShowEditWorkflowDialog, showEditWorkflowDialog} = useWorkflowEditorStore(
        useShallow((state) => ({
            setShowEditWorkflowDialog: state.setShowEditWorkflowDialog,
            showEditWorkflowDialog: state.showEditWorkflowDialog,
        }))
    );

    const createProjectWorkflowMutation = useCreateProjectWorkflow({bottomResizablePanelRef, projectId: project.id!});

    const {
        handleN8nWorkflowFileChange,
        handleWorkflowFileChange,
        importN8nWorkflowDisabled,
        isImportingN8nWorkflow,
        n8nWorkflowFileInputRef,
        workflowFileInputRef,
    } = useImportProjectWorkflow(project.id!);

    const navigate = useNavigate();
    const queryClient = useQueryClient();

    const {
        deleteProjectVersionPending,
        handleDeleteProjectAlertDialogClick,
        handleDeleteProjectVersion,
        handleDeleteWorkflowAlertDialogClick,
        handleDuplicateProjectClick,
        handleDuplicateWorkflowClick,
        handlePullProjectFromGitClick,
        handleRestoreProjectVersion,
        handleUpdateProjectGitConfigurationSubmit,
        projectGitConfiguration,
        projectVersions,
        restoreProjectVersionPending,
    } = useSettingsMenu({project, workflow});

    const projectTabButtons = (
        <ProjectTabButtons
            codeWorkflow={project.codeWorkflow}
            importN8nWorkflowDisabled={importN8nWorkflowDisabled}
            onDeleteProjectClick={() => setShowDeleteProjectAlertDialog(true)}
            onDuplicateProjectClick={handleDuplicateProjectClick}
            onImportN8nWorkflowClick={() => n8nWorkflowFileInputRef.current?.click()}
            onImportWorkflowClick={() => workflowFileInputRef.current?.click()}
            onNewWorkflowClick={() => setShowCreateWorkflowDialog(true)}
            onNewWorkflowFromTemplateClick={() => navigate(`/automation/projects/${project.id}/templates`)}
            onPublishToOrganizationClick={() => setShowProjectOrganizationTemplateDialog(true)}
            onPullProjectFromGitClick={handlePullProjectFromGitClick}
            onShareProject={() => setShowProjectShareDialog(true)}
            onShowEditProjectDialogClick={() => setShowEditProjectDialog(true)}
            onShowProjectGitConfigurationDialog={() => setShowProjectGitConfigurationDialog(true)}
            onShowProjectVersionHistorySheet={() => setShowProjectVersionHistorySheet(true)}
            projectGitConfigurationEnabled={projectGitConfiguration?.enabled ?? false}
            projectId={project.id!}
        />
    );

    const resolvedFirstTab: SettingsMenuFirstTabProps | undefined =
        firstTab ??
        (workflow
            ? {
                  ariaLabel: 'Workflow tab',
                  content: () => (
                      <WorkflowTabButtons
                          onDuplicateWorkflow={handleDuplicateWorkflowClick}
                          onPublishToOrganizationClick={() => setShowWorkflowOrganizationTemplateDialog(true)}
                          onShareWorkflow={() => setShowWorkflowShareDialog(true)}
                          onShowDeleteWorkflowAlertDialog={() => setShowDeleteWorkflowAlertDialog(true)}
                          onShowEditWorkflowDialog={() => setShowEditWorkflowDialog(true)}
                          workflowId={workflow.id!}
                      />
                  ),
                  label: 'Workflow',
                  value: 'workflow',
              }
            : undefined);

    useEffect(
        () => () => {
            setShowProjectOrganizationTemplateDialog(false);
            setShowWorkflowOrganizationTemplateDialog(false);
        },
        [project.id, workflow?.workflowUuid]
    );

    return (
        <>
            <DropdownMenu onOpenChange={setOpenDropdownMenu} open={openDropdownMenu}>
                <Tooltip>
                    <DropdownMenuTrigger
                        asChild
                        className="cursor-pointer data-[state=open]:bg-surface-brand-secondary data-[state=open]:text-content-brand-primary"
                    >
                        <TooltipTrigger asChild>
                            <Button
                                aria-label="Settings"
                                icon={
                                    isImportingN8nWorkflow ? (
                                        <LoaderCircleIcon className="animate-spin text-primary" />
                                    ) : (
                                        <SettingsIcon />
                                    )
                                }
                                size="icon"
                                variant="ghost"
                            />
                        </TooltipTrigger>
                    </DropdownMenuTrigger>

                    <TooltipContent>Project and workflow settings</TooltipContent>
                </Tooltip>

                <DropdownMenuContent align="end">
                    {project.codeWorkflow ? (
                        projectTabButtons
                    ) : (
                        <Tabs aria-label="Settings menu" defaultValue={resolvedFirstTab?.value ?? 'project'}>
                            {resolvedFirstTab && (
                                <TabsList className="rounded-none">
                                    <TabsTrigger
                                        aria-label={resolvedFirstTab.ariaLabel}
                                        className="w-1/2 px-9 py-1 data-[state=active]:shadow-none"
                                        value={resolvedFirstTab.value}
                                    >
                                        {resolvedFirstTab.label}
                                    </TabsTrigger>

                                    <TabsTrigger
                                        aria-label="Project tab"
                                        className="w-1/2 px-9 py-1 data-[state=active]:shadow-none"
                                        value="project"
                                    >
                                        Project
                                    </TabsTrigger>
                                </TabsList>
                            )}

                            {resolvedFirstTab && (
                                <TabsContent className="mt-0" value={resolvedFirstTab.value}>
                                    {resolvedFirstTab.content()}
                                </TabsContent>
                            )}

                            <TabsContent className="mt-0" value="project">
                                {projectTabButtons}
                            </TabsContent>
                        </Tabs>
                    )}
                </DropdownMenuContent>
            </DropdownMenu>

            <input
                accept=".json,.yaml,.yml"
                className="hidden"
                onChange={handleWorkflowFileChange}
                ref={workflowFileInputRef}
                type="file"
            />

            <input
                accept=".json"
                className="hidden"
                onChange={handleN8nWorkflowFileChange}
                ref={n8nWorkflowFileInputRef}
                type="file"
            />

            {showCreateWorkflowDialog && (
                <WorkflowDialog
                    createWorkflowMutation={createProjectWorkflowMutation}
                    onClose={() => setShowCreateWorkflowDialog(false)}
                    parentId={project.id}
                    useGetWorkflowQuery={useGetWorkflowQuery}
                />
            )}

            {showDeleteProjectAlertDialog && (
                <DeleteProjectAlertDialog
                    onClose={() => setShowDeleteProjectAlertDialog(false)}
                    onDelete={handleDeleteProjectAlertDialogClick}
                />
            )}

            {showDeleteWorkflowAlertDialog && (
                <DeleteWorkflowAlertDialog
                    onClose={() => setShowDeleteWorkflowAlertDialog(false)}
                    onDelete={() => {
                        handleDeleteWorkflowAlertDialogClick();

                        setShowDeleteWorkflowAlertDialog(false);
                    }}
                />
            )}

            {showEditProjectDialog && (
                <ProjectDialog onClose={() => setShowEditProjectDialog(false)} project={project} />
            )}

            {showEditWorkflowDialog && workflow && updateWorkflowMutation && (
                <WorkflowDialog
                    onClose={() => setShowEditWorkflowDialog(false)}
                    onSave={() =>
                        queryClient.invalidateQueries({
                            queryKey: ProjectWorkflowKeys.projectWorkflow(project.id!, parseInt(workflow.id!)),
                        })
                    }
                    updateWorkflowMutation={updateWorkflowMutation}
                    useGetWorkflowQuery={useGetWorkflowQuery}
                    workflowId={workflow.id!}
                />
            )}

            {showProjectGitConfigurationDialog && (
                <EEVersion hidden={true}>
                    <Suspense fallback={null}>
                        <ProjectGitConfigurationDialog
                            onClose={() => setShowProjectGitConfigurationDialog(false)}
                            onUpdateProjectGitConfigurationSubmit={handleUpdateProjectGitConfigurationSubmit}
                            projectGitConfiguration={projectGitConfiguration}
                            projectId={project.id!}
                        />
                    </Suspense>
                </EEVersion>
            )}

            {showProjectOrganizationTemplateDialog && (
                <EEVersion hidden={true}>
                    <Suspense fallback={null}>
                        <OrganizationTemplatePublishDialog
                            defaultName={project.name}
                            key={project.id}
                            onClose={() => setShowProjectOrganizationTemplateDialog(false)}
                            projectId={project.id!}
                            type={OrganizationTemplateType.Project}
                        />
                    </Suspense>
                </EEVersion>
            )}

            {showProjectShareDialog && (
                <ProjectShareDialog
                    onOpenChange={() => setShowProjectShareDialog(false)}
                    open={showProjectShareDialog}
                    projectId={project.id!}
                    projectUuid={project.uuid!}
                    projectVersion={project.lastProjectVersion!}
                />
            )}

            {showProjectVersionHistorySheet && projectVersions && (
                <ProjectVersionHistorySheet
                    deleteProjectVersionPending={deleteProjectVersionPending}
                    onDeleteProjectVersion={handleDeleteProjectVersion}
                    onRestoreProjectVersion={handleRestoreProjectVersion}
                    onSheetOpenChange={setShowProjectVersionHistorySheet}
                    projectId={project.id!}
                    projectVersions={projectVersions}
                    restoreProjectVersionPending={restoreProjectVersionPending}
                    sheetOpen={showProjectVersionHistorySheet}
                    unpublishedChanges={project.unpublishedChanges}
                />
            )}

            {showWorkflowOrganizationTemplateDialog && workflow && (
                <EEVersion hidden={true}>
                    <Suspense fallback={null}>
                        <OrganizationTemplatePublishDialog
                            defaultName={workflow.label ?? ''}
                            key={`${project.id}-${workflow.workflowUuid}`}
                            onClose={() => setShowWorkflowOrganizationTemplateDialog(false)}
                            projectId={project.id!}
                            type={OrganizationTemplateType.Workflow}
                            workflowUuid={workflow.workflowUuid!}
                        />
                    </Suspense>
                </EEVersion>
            )}

            {showWorkflowShareDialog && workflow && (
                <WorkflowShareDialog
                    onOpenChange={() => setShowWorkflowShareDialog(false)}
                    open={showWorkflowShareDialog}
                    projectVersion={project.lastProjectVersion!}
                    workflowId={workflow.id!}
                    workflowUuid={workflow.workflowUuid!}
                />
            )}
        </>
    );
};

export default SettingsMenu;
