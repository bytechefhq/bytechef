import AlertDialog from '@/components/AlertDialog';
import Button from '@/components/Button/Button';
import {
    DropdownMenu,
    DropdownMenuContent,
    DropdownMenuGroup,
    DropdownMenuItem,
    DropdownMenuSeparator,
    DropdownMenuTrigger,
} from '@/components/DropdownMenu/DropdownMenu';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import ProjectListItemPublishMenuItem from '@/pages/automation/projects/components/project-list/ProjectListItemPublishMenuItem';
import {DEVELOPMENT_ENVIRONMENT} from '@/shared/constants';
import {UNION_ENVIRONMENT_ID, useHasEmbeddedScope} from '@/shared/hooks/useHasEmbeddedScope';
import {
    AutomationProjectsQuery,
    useDeleteAutomationProjectMutation,
    useDuplicateAutomationProjectMutation,
} from '@/shared/middleware/graphql';
import {useQueryClient} from '@tanstack/react-query';
import {
    CodeIcon,
    CopyPlusIcon,
    DownloadIcon,
    EditIcon,
    EllipsisVerticalIcon,
    PlusIcon,
    SendIcon,
    Settings2Icon,
    Trash2Icon,
    UploadIcon,
    UsersIcon,
    WorkflowIcon,
} from 'lucide-react';
import {MouseEvent, useState} from 'react';
import {toast} from 'sonner';

import isEditableCodeLanguage from '../../utils/isEditableCodeLanguage';
import AutomationProjectUsageSheet from '../AutomationProjectUsageSheet';

type AutomationProjectType = AutomationProjectsQuery['automationProjects'][number];

export interface AutomationProjectListItemActionsPropsI {
    onCreateConfiguration: (project: AutomationProjectType) => void;
    onCreateWorkflow: (projectId: string) => void;
    onEditProject: (project: AutomationProjectType) => void;
    onEditProjectSource: (projectId: string) => void;
    onImportWorkflow: (projectId: string) => void;
    onPublishProject: (projectId: string) => void;
    onSelectWorkflow: (workflowUuid: string) => void;
    project: AutomationProjectType;
}

export const useAutomationProjectListItemActions = ({
    onCreateConfiguration,
    onCreateWorkflow,
    onEditProject,
    onEditProjectSource,
    onImportWorkflow,
    onPublishProject,
    onSelectWorkflow,
    project,
}: AutomationProjectListItemActionsPropsI) => {
    const [showDeleteDialog, setShowDeleteDialog] = useState(false);
    const [showUsageSheet, setShowUsageSheet] = useState(false);

    const canCreateConfiguration = useHasEmbeddedScope(
        'INTEGRATION_INSTANCE_CONFIGURATION_CREATE',
        DEVELOPMENT_ENVIRONMENT
    );
    const canCreateProject = useHasEmbeddedScope('INTEGRATION_CREATE', UNION_ENVIRONMENT_ID);
    const canCreateWorkflow = useHasEmbeddedScope('WORKFLOW_CREATE', DEVELOPMENT_ENVIRONMENT);
    const canDeleteProject = useHasEmbeddedScope('INTEGRATION_DELETE', UNION_ENVIRONMENT_ID);
    const canEditWorkflowOnUnion = useHasEmbeddedScope('WORKFLOW_EDIT', UNION_ENVIRONMENT_ID);
    const canManageSettings = useHasEmbeddedScope('INTEGRATION_SETTINGS', UNION_ENVIRONMENT_ID);
    const canPublishScope = useHasEmbeddedScope('INTEGRATION_PUBLISH', UNION_ENVIRONMENT_ID);

    const canPublishProject = canEditWorkflowOnUnion && canPublishScope;

    const queryClient = useQueryClient();

    const deleteProjectMutation = useDeleteAutomationProjectMutation({
        onSuccess: () => {
            void queryClient.invalidateQueries({queryKey: ['automationProjectCategories']});
            void queryClient.invalidateQueries({queryKey: ['automationProjectTags']});
            void queryClient.invalidateQueries({queryKey: ['automationProjects']});

            setShowDeleteDialog(false);
        },
    });

    const duplicateProjectMutation = useDuplicateAutomationProjectMutation({
        onSuccess: () => {
            void queryClient.invalidateQueries({queryKey: ['automationProjects']});

            toast('Project duplicated successfully.');
        },
    });

    const menu = (
        <DropdownMenu>
            <DropdownMenuTrigger asChild>
                <Button
                    aria-label="More Project Actions"
                    data-testid={`${project.id}-moreProjectActionsButton`}
                    icon={<EllipsisVerticalIcon />}
                    size="icon"
                    variant="ghost"
                />
            </DropdownMenuTrigger>

            <DropdownMenuContent align="end">
                <DropdownMenuGroup aria-label="Project Actions">
                    {canManageSettings && (
                        <DropdownMenuItem
                            aria-label="Edit Project"
                            icon={<EditIcon />}
                            label="Edit"
                            onClick={() => onEditProject(project)}
                        />
                    )}

                    {canPublishProject &&
                        (project.codeWorkflowProject ? (
                            <DropdownMenuItem
                                aria-label="Publish Project"
                                disabled={!project.codeWorkflowDraftPublishable}
                                icon={<SendIcon />}
                                label="Publish"
                                onClick={() => onPublishProject(project.id)}
                            />
                        ) : (
                            <ProjectListItemPublishMenuItem
                                onClick={() => onPublishProject(project.id)}
                                publishDisabledReason={
                                    project.workflowTemplates.length > 0
                                        ? undefined
                                        : 'Add a workflow before publishing the project.'
                                }
                            />
                        ))}

                    {canCreateProject && (
                        <DropdownMenuItem
                            aria-label="Duplicate Project"
                            icon={<CopyPlusIcon />}
                            label="Duplicate"
                            onClick={() => duplicateProjectMutation.mutate({id: project.id})}
                        />
                    )}

                    <DropdownMenuItem
                        aria-label="Export Project"
                        icon={<DownloadIcon />}
                        label="Export"
                        onClick={() =>
                            (window.location.href = `/api/automation/internal/projects/${project.id}/export`)
                        }
                    />

                    {project.codeWorkflowProject && isEditableCodeLanguage(project.codeWorkflowLanguage) && (
                        <DropdownMenuItem
                            aria-label="Edit Source"
                            icon={<CodeIcon />}
                            label="Edit Source"
                            onClick={() => onEditProjectSource(project.id)}
                        />
                    )}

                    <DropdownMenuItem
                        aria-label="Usage"
                        icon={<UsersIcon />}
                        label="Usage"
                        onClick={() => setShowUsageSheet(true)}
                    />
                </DropdownMenuGroup>

                <DropdownMenuSeparator />

                <DropdownMenuGroup aria-label="Workflow Actions">
                    {!project.codeWorkflowProject && canCreateWorkflow && (
                        <>
                            <DropdownMenuItem
                                aria-label="New Workflow"
                                icon={<PlusIcon />}
                                label="New Workflow"
                                onClick={() => onCreateWorkflow(project.id)}
                            />

                            <DropdownMenuItem
                                aria-label="Import Workflow"
                                icon={<UploadIcon />}
                                label="Import Workflow"
                                onClick={() => onImportWorkflow(project.id)}
                            />
                        </>
                    )}

                    {project.workflowTemplates.length > 0 && (
                        <DropdownMenuItem
                            aria-label="View Workflows"
                            icon={<WorkflowIcon />}
                            label="View Workflows"
                            onClick={() => onSelectWorkflow(project.workflowTemplates[0].workflowUuid)}
                        />
                    )}
                </DropdownMenuGroup>

                {canCreateConfiguration && (
                    <>
                        <DropdownMenuSeparator />

                        <DropdownMenuGroup aria-label="Configuration Actions">
                            <Tooltip>
                                <TooltipTrigger asChild>
                                    <span className="block">
                                        <DropdownMenuItem
                                            aria-label="New Configuration"
                                            disabled={!project.published}
                                            icon={<Settings2Icon />}
                                            label="New Configuration"
                                            onClick={() => onCreateConfiguration(project)}
                                        />
                                    </span>
                                </TooltipTrigger>

                                {!project.published && (
                                    <TooltipContent>Publish the project before configuring it.</TooltipContent>
                                )}
                            </Tooltip>
                        </DropdownMenuGroup>
                    </>
                )}

                {canDeleteProject && (
                    <>
                        <DropdownMenuSeparator />

                        <DropdownMenuItem
                            aria-label="Delete Project"
                            icon={<Trash2Icon />}
                            label="Delete"
                            onClick={(event: MouseEvent) => {
                                setShowDeleteDialog(true);

                                event.stopPropagation();
                            }}
                            variant="destructive"
                        />
                    </>
                )}
            </DropdownMenuContent>
        </DropdownMenu>
    );

    const dialogs = (
        <>
            <AlertDialog
                ariaLabel="Confirm Project Deletion"
                description="This action cannot be undone. This will permanently delete the project and the workflow templates it contains."
                isPending={deleteProjectMutation.isPending}
                onCancel={() => setShowDeleteDialog(false)}
                onConfirm={() => deleteProjectMutation.mutate({id: project.id})}
                open={showDeleteDialog}
            />

            {showUsageSheet && (
                <AutomationProjectUsageSheet
                    codeWorkflowProject={project.codeWorkflowProject}
                    onClose={() => setShowUsageSheet(false)}
                    projectName={project.name}
                    workflowTemplates={project.workflowTemplates}
                />
            )}
        </>
    );

    return {canManageSettings, dialogs, menu};
};
