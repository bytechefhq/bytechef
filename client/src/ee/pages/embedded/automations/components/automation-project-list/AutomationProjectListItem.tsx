import AlertDialog from '@/components/AlertDialog';
import Badge from '@/components/Badge/Badge';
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
import {CollapsibleTrigger} from '@/components/ui/collapsible';
import ProjectListItemPublishMenuItem from '@/pages/automation/projects/components/project-list/ProjectListItemPublishMenuItem';
import ListItemExpandButton from '@/shared/components/ListItemExpandButton';
import TagList from '@/shared/components/TagList';
import {DEVELOPMENT_ENVIRONMENT} from '@/shared/constants';
import {UNION_ENVIRONMENT_ID, useHasEmbeddedScope} from '@/shared/hooks/useHasEmbeddedScope';
import {
    AutomationProjectTagsQuery,
    AutomationProjectsQuery,
    useDeleteAutomationProjectMutation,
    useDuplicateAutomationProjectMutation,
} from '@/shared/middleware/graphql';
import getCodeWorkflowLanguageLabel from '@/shared/util/codeWorkflowLanguage-utils';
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
import {MouseEvent, useCallback, useMemo, useRef, useState} from 'react';
import {toast} from 'sonner';
import {twMerge} from 'tailwind-merge';

import isEditableCodeLanguage from '../../utils/isEditableCodeLanguage';
import AutomationProjectUsageSheet from '../AutomationProjectUsageSheet';

type AutomationProjectType = AutomationProjectsQuery['automationProjects'][number];
type EmbeddedTagType = AutomationProjectTagsQuery['automationProjectTags'][number];

interface AutomationProjectListItemProps {
    onCreateConfiguration: (project: AutomationProjectType) => void;
    onCreateWorkflow: (projectId: string) => void;
    onEditProject: (project: AutomationProjectType) => void;
    onEditProjectSource: (projectId: string) => void;
    onImportWorkflow: (projectId: string) => void;
    onPublishProject: (projectId: string) => void;
    onSelectWorkflow: (workflowUuid: string) => void;
    onUpdateTags: (project: AutomationProjectType, tagNames: string[]) => void;
    project: AutomationProjectType;
    tags: EmbeddedTagType[];
}

const AutomationProjectListItem = ({
    onCreateConfiguration,
    onCreateWorkflow,
    onEditProject,
    onEditProjectSource,
    onImportWorkflow,
    onPublishProject,
    onSelectWorkflow,
    onUpdateTags,
    project,
    tags,
}: AutomationProjectListItemProps) => {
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

    const workflowsCollapsibleTriggerRef = useRef<HTMLButtonElement | null>(null);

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

    const titleClassName = twMerge(
        'text-base font-semibold',
        project.workflowTemplates.length > 0 && 'underline-offset-4 hover:text-content-brand-primary hover:underline'
    );

    const projectTags = tags
        .filter((tag) => project.tagIds.includes(tag.id))
        .map((tag) => ({id: undefined, name: tag.name}));

    const remainingTags = tags
        .filter((tag) => !project.tagIds.includes(tag.id))
        .map((tag) => ({id: undefined, name: tag.name}));

    const updateTagsMutation = useMemo(
        () => ({
            mutate: (tagNames: string[]) => onUpdateTags(project, tagNames),
        }),
        // eslint-disable-next-line react-hooks/exhaustive-deps
        [onUpdateTags, project.id]
    );

    const expandable = project.workflowTemplates.length > 0 || project.configurationCount > 0;

    const lastPublishedDate = project.lastPublishedDate ? new Date(project.lastPublishedDate) : undefined;

    const handleProjectListItemClick = useCallback((event: MouseEvent) => {
        const target = event.target as HTMLElement;

        const interactiveSelectors = [
            '[data-interactive]',
            '[role="menuitem"]',
            '[role="menu"]',
            '[data-radix-dropdown-menu-trigger]',
            '[data-radix-collapsible-trigger]',
        ].join(', ');

        if (target.closest(interactiveSelectors) || workflowsCollapsibleTriggerRef.current?.contains(target)) {
            return;
        }

        workflowsCollapsibleTriggerRef.current?.click();
    }, []);

    return (
        <>
            <div
                aria-label={`${project.name}_container`}
                className={twMerge(
                    'flex w-full items-center justify-between rounded-md px-3 hover:bg-surface-neutral-primary-hover',
                    expandable && 'cursor-pointer'
                )}
                onClick={(event) => handleProjectListItemClick(event)}
                role="presentation"
            >
                <ListItemExpandButton hidden={!expandable} label="Toggle project" />

                <div className="flex min-w-0 flex-1 flex-col items-stretch gap-y-2 py-1 group-data-[state='open']:border-none sm:flex-row sm:items-center sm:gap-y-0">
                    <div aria-label={project.name} className="min-w-0 flex-1" data-testid="project-item">
                        <div className="flex items-center gap-2">
                            {project.description ? (
                                <Tooltip>
                                    <TooltipTrigger asChild>
                                        <button
                                            className={titleClassName}
                                            onClick={(event) => {
                                                event.stopPropagation();

                                                if (project.workflowTemplates.length > 0) {
                                                    onSelectWorkflow(project.workflowTemplates[0].workflowUuid);
                                                } else {
                                                    workflowsCollapsibleTriggerRef.current?.click();
                                                }
                                            }}
                                            type="button"
                                        >
                                            {project.name}
                                        </button>
                                    </TooltipTrigger>

                                    <TooltipContent>{project.description}</TooltipContent>
                                </Tooltip>
                            ) : (
                                <button
                                    className={titleClassName}
                                    onClick={(event) => {
                                        event.stopPropagation();

                                        if (project.workflowTemplates.length > 0) {
                                            onSelectWorkflow(project.workflowTemplates[0].workflowUuid);
                                        } else {
                                            workflowsCollapsibleTriggerRef.current?.click();
                                        }
                                    }}
                                    type="button"
                                >
                                    {project.name}
                                </button>
                            )}
                        </div>

                        <div className="relative mt-1 min-h-6 sm:flex sm:items-center sm:justify-between">
                            <div className="flex items-center gap-2">
                                <CollapsibleTrigger
                                    className="group flex items-center text-xs font-semibold text-muted-foreground"
                                    disabled={!expandable}
                                    ref={workflowsCollapsibleTriggerRef}
                                >
                                    <div className="mr-1">
                                        {project.workflowTemplates.length === 1
                                            ? `${project.workflowTemplates.length} workflow`
                                            : `${project.workflowTemplates.length} workflows`}
                                    </div>

                                    <span className="mx-1">-</span>

                                    <span className="mr-1">
                                        {project.configurationCount === 1
                                            ? '1 configuration'
                                            : `${project.configurationCount} configurations`}
                                    </span>
                                </CollapsibleTrigger>

                                <div onClick={(event) => event.stopPropagation()} role="presentation">
                                    <TagList
                                        getRequest={(_id, updatedTags) => updatedTags.map((tag) => tag.name)}
                                        id={0}
                                        readOnly={!canManageSettings}
                                        remainingTags={remainingTags}
                                        tags={projectTags}
                                        updateTagsMutation={updateTagsMutation}
                                    />
                                </div>
                            </div>
                        </div>
                    </div>

                    <div className="flex items-center justify-between gap-x-6 sm:justify-end [&>:last-child]:-ml-3">
                        <div className="flex w-24 shrink-0 justify-end">
                            {project.codeWorkflowProject && (
                                <Badge
                                    className="uppercase"
                                    label={
                                        getCodeWorkflowLanguageLabel(project.codeWorkflowLanguage ?? undefined) ??
                                        'Code'
                                    }
                                    styleType="secondary-filled"
                                    weight="semibold"
                                />
                            )}
                        </div>

                        <div className="flex items-center gap-x-3 sm:w-60 sm:shrink-0 sm:flex-col sm:items-end sm:gap-x-0 sm:gap-y-1 sm:*:flex sm:*:min-h-6 sm:*:items-center">
                            <div className="flex items-center space-x-2">
                                {project.published && !project.unpublishedChanges ? (
                                    <Badge
                                        className="flex space-x-1 border-transparent"
                                        styleType="success-outline"
                                        weight="semibold"
                                    >
                                        <span>V{project.lastPublishedVersion}</span>

                                        <span>PUBLISHED</span>
                                    </Badge>
                                ) : (
                                    <Badge className="flex space-x-1" styleType="secondary-filled" weight="semibold">
                                        <span>V{project.version}</span>

                                        <span>DRAFT</span>
                                    </Badge>
                                )}
                            </div>

                            <Tooltip>
                                <TooltipTrigger className="flex items-center text-sm text-content-neutral-secondary">
                                    {lastPublishedDate ? (
                                        <span className="text-xs">
                                            {`Published at ${lastPublishedDate.toLocaleDateString()} ${lastPublishedDate.toLocaleTimeString()}`}
                                        </span>
                                    ) : (
                                        <span className="text-xs">Not yet published</span>
                                    )}
                                </TooltipTrigger>

                                <TooltipContent side="left">Last Published Date</TooltipContent>
                            </Tooltip>
                        </div>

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

                                    {canPublishProject && project.codeWorkflowProject && (
                                        <DropdownMenuItem
                                            aria-label="Publish Project"
                                            disabled={!project.codeWorkflowDraftPublishable}
                                            icon={<SendIcon />}
                                            label="Publish"
                                            onClick={() => onPublishProject(project.id)}
                                        />
                                    )}

                                    {canPublishProject && !project.codeWorkflowProject && (
                                        <ProjectListItemPublishMenuItem
                                            hasWorkflows={project.workflowTemplates.length > 0}
                                            onClick={() => onPublishProject(project.id)}
                                        />
                                    )}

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

                                    {project.codeWorkflowProject &&
                                        isEditableCodeLanguage(project.codeWorkflowLanguage) && (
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
                                                    <TooltipContent>
                                                        Publish the project before configuring it.
                                                    </TooltipContent>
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
                    </div>
                </div>
            </div>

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
};

export default AutomationProjectListItem;
