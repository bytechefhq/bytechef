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
import {ButtonGroup} from '@/components/ui/button-group';
import {CollapsibleContent, CollapsibleTrigger} from '@/components/ui/collapsible';
import ProjectDeploymentDialog from '@/pages/automation/project-deployments/components/project-deployment-dialog/ProjectDeploymentDialog';
import useOpenSavedProjectDeployment from '@/pages/automation/project-deployments/hooks/useOpenSavedProjectDeployment';
import {ProjectShareDialog} from '@/pages/automation/project/components/ProjectShareDialog';
import {useConvertN8nToWorkflow} from '@/pages/automation/project/hooks/useConverterN8nToWorkflow';
import handleImportN8nWorkflow from '@/pages/automation/project/utils/handleImportN8nWorkflow';
import handleImportWorkflow from '@/pages/automation/project/utils/handleImportWorkflow';
import ProjectPublishDialog from '@/pages/automation/projects/components/ProjectPublishDialog';
import ProjectListItemNewDeploymentMenuItem from '@/pages/automation/projects/components/project-list/ProjectListItemNewDeploymentMenuItem';
import ProjectListItemPublishMenuItem from '@/pages/automation/projects/components/project-list/ProjectListItemPublishMenuItem';
import ProjectListItemTabs, {
    ProjectListItemTabType,
} from '@/pages/automation/projects/components/project-list/ProjectListItemTabs';
import {useProjectListItemScopes} from '@/pages/automation/projects/hooks/useProjectListItemScopes';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import ListItemExpandButton from '@/shared/components/ListItemExpandButton';
import ResourceVisibilityBadge from '@/shared/components/visibility/ResourceVisibilityBadge';
import ResourceVisibilityPicker from '@/shared/components/visibility/ResourceVisibilityPicker';
import WorkflowDialog from '@/shared/components/workflow/WorkflowDialog';
import {DEVELOPMENT_ENVIRONMENT} from '@/shared/constants';
import EEVersion from '@/shared/edition/EEVersion';
import {ProjectGitConfigurationI, getProjectGitApi} from '@/shared/edition/project-git/projectGitApi';
import {useAnalytics} from '@/shared/hooks/useAnalytics';
import {useHasEnabledAiProvider} from '@/shared/hooks/useHasEnabledAiProvider';
import {useProjectVisibility} from '@/shared/hooks/useProjectVisibility';
import {Project, Tag} from '@/shared/middleware/automation/configuration';
import {useUpdateProjectTagsMutation} from '@/shared/mutations/automation/projectTags.mutations';
import {useDeleteProjectMutation, useDuplicateProjectMutation} from '@/shared/mutations/automation/projects.mutations';
import {useCreateProjectWorkflowMutation} from '@/shared/mutations/automation/workflows.mutations';
import {ProjectCategoryKeys} from '@/shared/queries/automation/projectCategories.queries';
import {useGetWorkspaceProjectDeploymentsQuery} from '@/shared/queries/automation/projectDeployments.queries';
import {ProjectTagKeys} from '@/shared/queries/automation/projectTags.queries';
import {ProjectKeys} from '@/shared/queries/automation/projects.queries';
import {useGetWorkflowQuery} from '@/shared/queries/automation/workflows.queries';
import {useApplicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {useFeatureFlagsStore} from '@/shared/stores/useFeatureFlagsStore';
import getCodeWorkflowLanguageLabel, {isJavaCodeWorkflow} from '@/shared/util/codeWorkflowLanguage-utils';
import {useQueryClient} from '@tanstack/react-query';
import {
    ChevronDownIcon,
    CopyPlusIcon,
    DownloadIcon,
    EditIcon,
    EllipsisVerticalIcon,
    GitBranchIcon,
    GitPullRequestArrowIcon,
    LayoutTemplateIcon,
    LoaderCircleIcon,
    PlusIcon,
    Share2Icon,
    Trash2Icon,
    UploadIcon,
    WorkflowIcon,
} from 'lucide-react';
import {MouseEvent, ReactNode, Suspense, lazy, useCallback, useRef, useState} from 'react';
import {Link, useNavigate, useSearchParams} from 'react-router-dom';
import {toast} from 'sonner';
import {twMerge} from 'tailwind-merge';

import TagList from '../../../../../shared/components/TagList';
import ProjectDialog from '../ProjectDialog';

interface ProjectItemProps {
    activeTab?: ProjectListItemTabType;
    agentCount: number;
    agentsActions?: ReactNode;
    agentsContent: ReactNode;
    defaultTab?: ProjectListItemTabType;
    deploymentsContent: ReactNode;
    onTabChange: (tab?: ProjectListItemTabType, expandedProjectDeploymentId?: number) => void;
    project: Project;
    projectGitConfiguration?: ProjectGitConfigurationI;
    remainingTags?: Tag[];
    workflowsContent: ReactNode;
}

const ProjectGitConfigurationDialog = lazy(
    () => import('@/ee/pages/automation/project/components/ProjectGitConfigurationDialog')
);

const ProjectListItem = ({
    activeTab,
    agentCount,
    agentsActions,
    agentsContent,
    defaultTab = 'workflows',
    deploymentsContent,
    onTabChange,
    project,
    projectGitConfiguration,
    remainingTags,
    workflowsContent,
}: ProjectItemProps) => {
    const javaCodeWorkflow = isJavaCodeWorkflow(project.codeWorkflow, project.codeWorkflowLanguage);

    const [showDeleteDialog, setShowDeleteDialog] = useState(false);
    const [showEditDialog, setShowEditDialog] = useState(false);
    const [showProjectDeploymentDialog, setShowProjectDeploymentDialog] = useState(false);
    const [showProjectGitConfigurationDialog, setShowProjectGitConfigurationDialog] = useState(false);
    const [showProjectShareDialog, setShowProjectShareDialog] = useState(false);
    const [showPublishProjectDialog, setShowPublishProjectDialog] = useState(false);
    const [showWorkflowDialog, setShowWorkflowDialog] = useState(false);

    const hiddenFileInputRef = useRef<HTMLInputElement>(null);
    const converterHiddenFileInputRef = useRef<HTMLInputElement>(null);

    const {captureProjectWorkflowCreated, captureProjectWorkflowImported} = useAnalytics();
    const templatesSubmissionForm = useApplicationInfoStore((state) => state.templatesSubmissionForm.projects);
    const workflowTemplatesEnabled = useApplicationInfoStore((state) => state.workflowTemplates.enabled);

    const navigate = useNavigate();

    const openSavedProjectDeployment = useOpenSavedProjectDeployment({
        onDevelopmentDeploymentSaved: (projectDeploymentId) => onTabChange('deployments', projectDeploymentId),
        projectId: project.id,
    });
    const [searchParams] = useSearchParams();

    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);
    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const {
        canConfigureProjectGit,
        canCreateProject,
        canCreateWorkflow,
        canDeleteProject,
        canDeployProject,
        canEditProject,
        canManageProjectGit,
        canManageProjectSettings,
        canPublishProject,
        canPullProjectFromGit,
    } = useProjectListItemScopes(currentWorkspaceId);

    const projectVisibility = useProjectVisibility({
        createdBy: project.createdBy,
        projectId: project.id,
        visibility: project.visibility,
    });

    const projectDeploymentsQuery = useGetWorkspaceProjectDeploymentsQuery(
        {
            environmentId: currentEnvironmentId,
            id: currentWorkspaceId ?? 0,
            projectId: project.id ?? 0,
        },
        false
    );

    const ff_1039 = useFeatureFlagsStore()('ff-1039');

    const queryClient = useQueryClient();

    const {convertN8nWorkflow} = useConvertN8nToWorkflow();
    const {hasEnabledAiProvider, isPending: isAiProviderCheckPending} = useHasEnabledAiProvider();

    const importN8nWorkflowDisabled = !isAiProviderCheckPending && !hasEnabledAiProvider;
    const deploymentCount = project.developmentDeploymentCount;
    const workflowCount = project.projectWorkflowIds?.length ?? 0;
    const hasWorkflows = workflowCount > 0;
    const expandable = hasWorkflows || agentCount > 0 || deploymentCount !== 0 || defaultTab === 'agents';
    const isPublished = !!(project.lastPublishedDate && project.lastProjectVersion);
    const showPublishedBadge = isPublished && !project.unpublishedChanges;
    const [isImportingN8nWorkflow, setIsImportingN8nWorkflow] = useState(false);

    const createProjectWorkflowMutation = useCreateProjectWorkflowMutation({
        onSuccess: (response) => {
            captureProjectWorkflowCreated();

            void queryClient.invalidateQueries({queryKey: ProjectKeys.projects});

            void navigate(`/automation/projects/${project.id}/project-workflows/${response.projectWorkflowId}`);
        },
    });

    const deleteProjectMutation = useDeleteProjectMutation({
        onSuccess: (_, projectId) => {
            void queryClient.cancelQueries({queryKey: ProjectKeys.project(projectId)});
            queryClient.removeQueries({queryKey: ProjectKeys.project(projectId)});

            void queryClient.invalidateQueries({queryKey: ProjectKeys.projects});
            void queryClient.invalidateQueries({
                queryKey: ProjectCategoryKeys.projectCategories(currentWorkspaceId!),
            });
            void queryClient.invalidateQueries({
                queryKey: ProjectTagKeys.projectTags,
            });

            setShowDeleteDialog(false);
        },
    });

    const duplicateProjectMutation = useDuplicateProjectMutation({
        onSuccess: () => {
            void queryClient.invalidateQueries({queryKey: ProjectKeys.projects});

            toast('Project duplicated successfully.');
        },
    });

    const importProjectWorkflowMutation = useCreateProjectWorkflowMutation({
        onSuccess: () => {
            captureProjectWorkflowImported();

            void queryClient.invalidateQueries({queryKey: ProjectKeys.project(project.id!)});
            void queryClient.invalidateQueries({queryKey: ProjectKeys.projects});

            if (hiddenFileInputRef.current) {
                hiddenFileInputRef.current.value = '';
            }

            toast('Workflow is imported.');

            if (!activeTab) {
                onTabChange('workflows');
            }
        },
    });

    const pullProjectFromGitMutation = getProjectGitApi().usePullProjectFromGitMutation({
        onSuccess: () => {
            void queryClient.invalidateQueries({queryKey: ProjectKeys.projects});

            toast('Project pulled from git repository successfully.');
        },
    });

    const updateProjectGitConfigurationMutation = getProjectGitApi().useUpdateProjectGitConfigurationMutation({});

    const updateProjectTagsMutation = useUpdateProjectTagsMutation({
        onSuccess: () => {
            void queryClient.invalidateQueries({queryKey: ProjectKeys.projects});
            void queryClient.invalidateQueries({
                queryKey: ProjectTagKeys.projectTags,
            });
        },
    });

    const handleUpdateProjectGitConfigurationSubmit = ({
        onSuccess,
        projectGitConfiguration,
    }: {
        projectGitConfiguration: {branch: string; enabled: boolean};
        onSuccess: () => void;
    }) => {
        updateProjectGitConfigurationMutation.mutate(
            {
                id: project.id!,
                projectGitConfiguration,
            },
            {
                onSuccess,
            }
        );
    };

    const handlePullProjectFromGitClick = () => {
        pullProjectFromGitMutation.mutate({id: project.id!});
    };

    const handleNewDeploymentClick = () => {
        if (!currentWorkspaceId || !project.id) {
            return;
        }

        setShowProjectDeploymentDialog(true);

        void projectDeploymentsQuery.refetch();
    };

    const projectUrl = `/automation/projects/${project.id}/project-workflows/${project.projectWorkflowIds?.[0]}?${searchParams}`;

    const handleProjectListItemClick = useCallback(
        (event: MouseEvent) => {
            if (!expandable || showProjectDeploymentDialog) {
                return;
            }

            const target = event.target as HTMLElement;

            const interactiveSelectors = [
                '[data-interactive]',
                '[role="menu"]',
                '[data-radix-dropdown-menu-item]',
                '[data-radix-dropdown-menu-trigger]',
                '[data-radix-collapsible-trigger]',
            ].join(', ');

            if (target.closest(interactiveSelectors)) {
                return;
            }

            onTabChange(activeTab ? undefined : defaultTab);
        },
        [activeTab, defaultTab, expandable, onTabChange, showProjectDeploymentDialog]
    );

    const renderVisibilityPicker = () => {
        if (!projectVisibility.canManage) {
            return null;
        }

        return (
            <div className="min-w-64 p-3">
                <ResourceVisibilityPicker
                    grantedUserIds={projectVisibility.grantedUserIds}
                    onGrantedUserIdsChange={projectVisibility.onGrantedUserIdsChange}
                    onVisibilityChange={projectVisibility.onVisibilityChange}
                    visibility={project.visibility || 'WORKSPACE'}
                    workspaceMembers={projectVisibility.workspaceMembers}
                />
            </div>
        );
    };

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

                <div className="flex flex-1 items-center py-1 group-data-[state='open']/project:border-none">
                    <div
                        aria-label={project.id?.toString() ?? project.name}
                        className="flex-1"
                        data-testid="project-item"
                    >
                        <div className="flex items-center gap-2">
                            {hasWorkflows && !javaCodeWorkflow ? (
                                <Link
                                    aria-label="Project title link"
                                    className="group/title"
                                    onClick={(event) => event.stopPropagation()}
                                    to={projectUrl}
                                >
                                    {project.description ? (
                                        <Tooltip>
                                            <TooltipTrigger asChild>
                                                <span className="text-base font-semibold underline-offset-4 group-hover/title:text-content-brand-primary group-hover/title:underline">
                                                    {project.name}
                                                </span>
                                            </TooltipTrigger>

                                            <TooltipContent>{project.description}</TooltipContent>
                                        </Tooltip>
                                    ) : (
                                        <span className="text-base font-semibold underline-offset-4 group-hover/title:text-content-brand-primary group-hover/title:underline">
                                            {project.name}
                                        </span>
                                    )}
                                </Link>
                            ) : project.description ? (
                                <Tooltip>
                                    <TooltipTrigger>
                                        <span className="text-base font-semibold">{project.name}</span>
                                    </TooltipTrigger>

                                    <TooltipContent>{project.description}</TooltipContent>
                                </Tooltip>
                            ) : (
                                <span className="text-base font-semibold">{project.name}</span>
                            )}

                            {project.codeWorkflow && (
                                <Badge
                                    label={getCodeWorkflowLanguageLabel(project.codeWorkflowLanguage) ?? 'Code'}
                                    styleType="secondary-filled"
                                    weight="semibold"
                                />
                            )}

                            {projectVisibility.enabled && !projectVisibility.canManage && (
                                <ResourceVisibilityBadge visibility={project.visibility || 'WORKSPACE'} />
                            )}

                            {projectVisibility.canManage && (
                                <div onClick={(event) => event.stopPropagation()}>
                                    <DropdownMenu>
                                        <DropdownMenuTrigger asChild>
                                            <button
                                                aria-label="Change visibility"
                                                className="cursor-pointer rounded-sm hover:bg-surface-neutral-primary-hover"
                                                type="button"
                                            >
                                                <ResourceVisibilityBadge
                                                    grantedUserCount={projectVisibility.grantedUserIds.length}
                                                    visibility={project.visibility || 'WORKSPACE'}
                                                />
                                            </button>
                                        </DropdownMenuTrigger>

                                        <DropdownMenuContent align="start" className="p-0">
                                            {renderVisibilityPicker()}
                                        </DropdownMenuContent>
                                    </DropdownMenu>
                                </div>
                            )}
                        </div>

                        <div className="relative mt-1 min-h-6 sm:flex sm:items-center sm:justify-between">
                            <div className="flex min-h-6 items-center gap-2">
                                <CollapsibleTrigger
                                    className="group mr-2 flex shrink-0 items-center text-xs font-semibold whitespace-nowrap text-muted-foreground"
                                    disabled={!expandable}
                                >
                                    <span className="mr-1">
                                        {workflowCount === 1 ? '1 workflow' : `${workflowCount} workflows`}
                                    </span>

                                    <span className="mx-1">-</span>

                                    <span className="mr-1">
                                        {deploymentCount === undefined
                                            ? 'deployments'
                                            : deploymentCount === 1
                                              ? '1 deployment'
                                              : `${deploymentCount} deployments`}
                                    </span>
                                </CollapsibleTrigger>

                                <div onClick={(event) => event.stopPropagation()} role="presentation">
                                    {project.tags && (
                                        <TagList
                                            getRequest={(id, tags) => ({
                                                id: id!,
                                                updateTagsRequest: {
                                                    tags: tags || [],
                                                },
                                            })}
                                            id={project.id!}
                                            readOnly={!canEditProject}
                                            remainingTags={remainingTags}
                                            tags={project.tags}
                                            updateTagsMutation={updateProjectTagsMutation}
                                        />
                                    )}
                                </div>
                            </div>
                        </div>
                    </div>

                    <div className="flex items-center justify-end gap-x-6 [&>:last-child]:-ml-3">
                        <div className="flex flex-col items-end gap-y-1 *:flex *:min-h-6 *:items-center">
                            <div className="flex items-center space-x-2">
                                {showPublishedBadge ? (
                                    <Badge
                                        className="flex space-x-1 border-transparent"
                                        styleType="success-outline"
                                        weight="semibold"
                                    >
                                        <span>V{project.lastProjectVersion! - 1}</span>

                                        <span>PUBLISHED</span>
                                    </Badge>
                                ) : (
                                    <Badge className="flex space-x-1" styleType="secondary-filled" weight="semibold">
                                        <span>V{project.lastProjectVersion}</span>

                                        <span>{project.lastStatus}</span>
                                    </Badge>
                                )}
                            </div>

                            <Tooltip>
                                <TooltipTrigger>
                                    <div className="flex items-center text-sm text-muted-foreground sm:mt-0">
                                        {project.lastPublishedDate ? (
                                            <span className="text-xs">
                                                {`Published at ${project.lastPublishedDate?.toLocaleDateString()} ${project.lastPublishedDate?.toLocaleTimeString()}`}
                                            </span>
                                        ) : (
                                            <span className="text-xs">Not yet published</span>
                                        )}
                                    </div>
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
                                    {canEditProject && (
                                        <DropdownMenuItem
                                            aria-label="Edit Project"
                                            icon={<EditIcon />}
                                            label="Edit"
                                            onClick={() => setShowEditDialog(true)}
                                        />
                                    )}

                                    {canPublishProject && (
                                        <ProjectListItemPublishMenuItem
                                            hasWorkflows={hasWorkflows}
                                            onClick={() => setShowPublishProjectDialog(true)}
                                        />
                                    )}

                                    {canCreateProject && (
                                        <DropdownMenuItem
                                            aria-label="Duplicate Project"
                                            icon={<CopyPlusIcon />}
                                            label="Duplicate"
                                            onClick={() => duplicateProjectMutation.mutate(project.id!)}
                                        />
                                    )}

                                    {canManageProjectSettings && (
                                        <DropdownMenuItem
                                            aria-label="Share Project"
                                            icon={<Share2Icon />}
                                            label="Share"
                                            onClick={() => setShowProjectShareDialog(true)}
                                        />
                                    )}

                                    {templatesSubmissionForm && (
                                        <DropdownMenuItem
                                            aria-label="Share with Community"
                                            icon={<Share2Icon />}
                                            label="Share with Community"
                                            onClick={() => window.open(templatesSubmissionForm, '_blank')}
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
                                </DropdownMenuGroup>

                                <DropdownMenuSeparator />

                                <DropdownMenuGroup aria-label="Workflow Actions">
                                    {canCreateWorkflow && (
                                        <>
                                            <DropdownMenuItem
                                                aria-label="New Workflow"
                                                icon={<PlusIcon />}
                                                label="New Workflow"
                                                onSelect={() => setShowWorkflowDialog(true)}
                                            />

                                            <DropdownMenuItem
                                                aria-label="Import Workflow"
                                                icon={<UploadIcon />}
                                                label="Import Workflow"
                                                onSelect={() => hiddenFileInputRef.current?.click()}
                                            />
                                        </>
                                    )}

                                    {hasWorkflows && (
                                        <DropdownMenuItem
                                            aria-label="View Workflows"
                                            icon={<WorkflowIcon />}
                                            label="View Workflows"
                                            onClick={() =>
                                                navigate(
                                                    `/automation/projects/${project?.id}/project-workflows/${project?.projectWorkflowIds![0]}`
                                                )
                                            }
                                        />
                                    )}
                                </DropdownMenuGroup>

                                {canDeployProject && (
                                    <>
                                        <DropdownMenuSeparator />

                                        <DropdownMenuGroup aria-label="Deployment Actions">
                                            <ProjectListItemNewDeploymentMenuItem
                                                hasWorkflows={hasWorkflows}
                                                isPublished={isPublished}
                                                onClick={handleNewDeploymentClick}
                                            />
                                        </DropdownMenuGroup>
                                    </>
                                )}

                                {ff_1039 && canManageProjectGit && (
                                    <EEVersion hidden={true}>
                                        <DropdownMenuSeparator />

                                        {canPullProjectFromGit && (
                                            <DropdownMenuItem
                                                aria-label="Pull Project from Git"
                                                disabled={!projectGitConfiguration?.enabled}
                                                icon={<GitPullRequestArrowIcon />}
                                                label="Pull Project from Git"
                                                onClick={handlePullProjectFromGitClick}
                                            />
                                        )}

                                        {canConfigureProjectGit && (
                                            <DropdownMenuItem
                                                aria-label="Git Configuration"
                                                icon={<GitBranchIcon />}
                                                label="Git Configuration"
                                                onClick={() => setShowProjectGitConfigurationDialog(true)}
                                            />
                                        )}
                                    </EEVersion>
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

            <CollapsibleContent className="mt-1 mr-3 mb-3 ml-11">
                <ProjectListItemTabs
                    actions={
                        activeTab === 'workflows' && hasWorkflows && !project.codeWorkflow && canCreateWorkflow ? (
                            <ButtonGroup aria-label="Workflow Creation Actions">
                                <Button
                                    aria-label="Create Workflow"
                                    onClick={(event) => {
                                        event.stopPropagation();

                                        setShowWorkflowDialog(true);
                                    }}
                                    size="sm"
                                    variant="secondary"
                                >
                                    <PlusIcon />
                                    New Workflow
                                </Button>

                                <DropdownMenu>
                                    <DropdownMenuTrigger asChild>
                                        <Button
                                            aria-label="More Workflow Creation Actions"
                                            icon={
                                                isImportingN8nWorkflow ? (
                                                    <LoaderCircleIcon className="animate-spin text-primary" />
                                                ) : (
                                                    <ChevronDownIcon />
                                                )
                                            }
                                            size="sm"
                                            variant="secondary"
                                        >
                                            <> </>
                                        </Button>
                                    </DropdownMenuTrigger>

                                    <DropdownMenuContent align="end">
                                        {workflowTemplatesEnabled && (
                                            <DropdownMenuItem
                                                aria-label="Create Workflow from Template"
                                                icon={<LayoutTemplateIcon />}
                                                label="From Template"
                                                onClick={(event) => {
                                                    event.stopPropagation();

                                                    void navigate(`./${project.id}/templates`);
                                                }}
                                            />
                                        )}

                                        <DropdownMenuItem
                                            aria-label="Import Workflow"
                                            icon={<UploadIcon />}
                                            label="Import Workflow"
                                            onClick={(event) => {
                                                event.stopPropagation();

                                                if (hiddenFileInputRef.current) {
                                                    hiddenFileInputRef.current.click();
                                                }
                                            }}
                                        />

                                        <Tooltip>
                                            <TooltipTrigger asChild>
                                                <span className="block">
                                                    <DropdownMenuItem
                                                        aria-label="Import n8n Workflow"
                                                        disabled={importN8nWorkflowDisabled}
                                                        icon={<UploadIcon />}
                                                        label="Import n8n Workflow"
                                                        onClick={() => {
                                                            if (converterHiddenFileInputRef.current) {
                                                                converterHiddenFileInputRef.current.click();
                                                            }
                                                        }}
                                                    />
                                                </span>
                                            </TooltipTrigger>

                                            {importN8nWorkflowDisabled && (
                                                <TooltipContent>
                                                    Enable an AI provider to import n8n workflows.
                                                </TooltipContent>
                                            )}
                                        </Tooltip>
                                    </DropdownMenuContent>
                                </DropdownMenu>
                            </ButtonGroup>
                        ) : activeTab === 'deployments' && canDeployProject && isPublished && deploymentCount !== 0 ? (
                            <ProjectDeploymentDialog
                                onSuccess={(projectDeploymentId) => onTabChange('deployments', projectDeploymentId)}
                                projectDeployment={{
                                    environmentId: DEVELOPMENT_ENVIRONMENT,
                                    name: project.name,
                                    projectId: project.id,
                                }}
                                redirectOnSubmit={false}
                                triggerNode={
                                    <Button aria-label="Create Deployment" size="sm" variant="secondary">
                                        <PlusIcon />
                                        New Deployment
                                    </Button>
                                }
                            />
                        ) : activeTab === 'agents' ? (
                            <div onClick={(event) => event.stopPropagation()}>{agentsActions}</div>
                        ) : undefined
                    }
                    activeTab={activeTab ?? defaultTab}
                    agentCount={agentCount}
                    agentsContent={agentsContent}
                    deploymentsContent={deploymentsContent}
                    onTabChange={(tab) => onTabChange(tab)}
                    workflowCount={workflowCount}
                    workflowsContent={workflowsContent}
                />
            </CollapsibleContent>

            <AlertDialog
                ariaLabel="Confirm Project Deletion"
                description="This action cannot be undone. This will permanently delete the project and workflows it contains."
                isPending={deleteProjectMutation.isPending}
                onCancel={() => setShowDeleteDialog(false)}
                onConfirm={() => {
                    if (project.id) {
                        deleteProjectMutation.mutate(project.id);
                    }
                }}
                open={showDeleteDialog}
            />

            {showEditDialog && <ProjectDialog onClose={() => setShowEditDialog(false)} project={project} />}

            {showProjectDeploymentDialog && (
                <ProjectDeploymentDialog
                    onClose={() => setShowProjectDeploymentDialog(false)}
                    onSuccess={openSavedProjectDeployment}
                    projectDeployment={{
                        name: project.name,
                        projectId: project.id,
                    }}
                    projectDeployments={projectDeploymentsQuery.data}
                    projectDeploymentsLoading={projectDeploymentsQuery.isFetching}
                    redirectOnSubmit={false}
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

            {showProjectShareDialog && (
                <ProjectShareDialog
                    onOpenChange={() => setShowProjectShareDialog(false)}
                    open={showProjectShareDialog}
                    projectId={project.id!}
                    projectUuid={project.uuid!}
                    projectVersion={project.lastProjectVersion!}
                />
            )}

            {showPublishProjectDialog && !!project.id && (
                <ProjectPublishDialog onClose={() => setShowPublishProjectDialog(false)} project={project} />
            )}

            {showWorkflowDialog && (
                <WorkflowDialog
                    createWorkflowMutation={createProjectWorkflowMutation}
                    onClose={() => setShowWorkflowDialog(false)}
                    parentId={project.id}
                    useGetWorkflowQuery={useGetWorkflowQuery}
                />
            )}

            <input
                accept=".json,.yaml,.yml"
                alt="file"
                className="hidden"
                data-testid={`${project.id}-importWorkflowHiddenInput`}
                onChange={(event) => handleImportWorkflow(event, project.id!, importProjectWorkflowMutation)}
                ref={hiddenFileInputRef}
                type="file"
            />

            <input
                accept=".json"
                className="hidden"
                onChange={async (event) => {
                    if (!event.target.files?.length) return;

                    try {
                        setIsImportingN8nWorkflow(true);
                        await handleImportN8nWorkflow(
                            event,
                            project.id!,
                            importProjectWorkflowMutation,
                            convertN8nWorkflow
                        );
                    } finally {
                        setIsImportingN8nWorkflow(false);

                        if (converterHiddenFileInputRef.current) {
                            converterHiddenFileInputRef.current.value = '';
                        }
                    }
                }}
                ref={converterHiddenFileInputRef}
                type="file"
            />
        </>
    );
};

export default ProjectListItem;
