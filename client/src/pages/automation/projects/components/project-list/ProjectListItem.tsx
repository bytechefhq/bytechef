import Badge from '@/components/Badge/Badge';
import {DropdownMenu, DropdownMenuContent, DropdownMenuTrigger} from '@/components/DropdownMenu/DropdownMenu';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {CollapsibleContent, CollapsibleTrigger} from '@/components/ui/collapsible';
import ProjectListItemTabs, {
    ProjectListItemTabType,
} from '@/pages/automation/projects/components/project-list/ProjectListItemTabs';
import {useProjectListItemActions} from '@/pages/automation/projects/components/project-list/useProjectListItemActions';
import {useProjectListItemScopes} from '@/pages/automation/projects/hooks/useProjectListItemScopes';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import ListItemExpandButton from '@/shared/components/ListItemExpandButton';
import ResourceVisibilityBadge from '@/shared/components/visibility/ResourceVisibilityBadge';
import ResourceVisibilityPicker from '@/shared/components/visibility/ResourceVisibilityPicker';
import {ProjectGitConfigurationI} from '@/shared/edition/project-git/projectGitApi';
import {useProjectVisibility} from '@/shared/hooks/useProjectVisibility';
import {Project, Tag} from '@/shared/middleware/automation/configuration';
import getCodeWorkflowLanguageLabel, {isJavaCodeWorkflow} from '@/shared/util/codeWorkflowLanguage-utils';
import {MouseEvent, ReactNode, useCallback} from 'react';
import {Link, useSearchParams} from 'react-router-dom';

import TagList from '../../../../../shared/components/TagList';

interface ProjectItemProps {
    activeTab?: ProjectListItemTabType;
    agentCount: number;
    agentsActions?: ReactNode;
    agentsContent: ReactNode;
    appCount?: number;
    appsActions?: ReactNode;
    appsContent?: ReactNode;
    dataSyncCount: number;
    dataSyncsActions?: ReactNode;
    dataSyncsContent: ReactNode;
    defaultTab?: ProjectListItemTabType;
    deploymentsContent: ReactNode;
    firstAgentPath?: string;
    firstAppPath?: string;
    firstDataSyncPath?: string;
    onTabChange: (tab?: ProjectListItemTabType, expandedProjectDeploymentId?: number) => void;
    project: Project;
    projectGitConfiguration?: ProjectGitConfigurationI;
    remainingTags?: Tag[];
    workflowsContent: ReactNode;
}

const ProjectListItem = ({
    activeTab,
    agentCount,
    agentsActions,
    agentsContent,
    appCount,
    appsActions,
    appsContent,
    dataSyncCount,
    dataSyncsActions,
    dataSyncsContent,
    defaultTab = 'workflows',
    deploymentsContent,
    firstAgentPath,
    firstAppPath,
    firstDataSyncPath,
    onTabChange,
    project,
    projectGitConfiguration,
    remainingTags,
    workflowsContent,
}: ProjectItemProps) => {
    const javaCodeWorkflow = isJavaCodeWorkflow(project.codeWorkflow, project.codeWorkflowLanguage);

    const [searchParams] = useSearchParams();

    const {deploymentDialogOpen, dialogs, menu, tabActions, updateProjectTagsMutation} = useProjectListItemActions({
        activeTab,
        onTabChange,
        project,
        projectGitConfiguration,
    });

    const deploymentCount = project.developmentDeploymentCount;
    const workflowCount = project.projectWorkflowIds?.length ?? 0;
    const hasWorkflows = workflowCount > 0;
    const isPublished = !!(project.lastPublishedDate && project.lastProjectVersion);
    const showPublishedBadge = isPublished && !project.unpublishedChanges;

    const projectUrl = hasWorkflows
        ? javaCodeWorkflow
            ? undefined
            : `/automation/projects/${project.id}/project-workflows/${project.projectWorkflowIds?.[0]}?${searchParams}`
        : firstAgentPath || firstDataSyncPath || firstAppPath;

    const handleProjectListItemClick = useCallback(
        (event: MouseEvent) => {
            if (deploymentDialogOpen) {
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
        [activeTab, defaultTab, deploymentDialogOpen, onTabChange]
    );

    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const {canEditProject} = useProjectListItemScopes(currentWorkspaceId);

    const projectVisibility = useProjectVisibility({
        createdBy: project.createdBy,
        projectId: project.id,
        visibility: project.visibility,
    });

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
                className="flex w-full cursor-pointer items-center justify-between rounded-md px-3 hover:bg-surface-neutral-primary-hover"
                onClick={(event) => handleProjectListItemClick(event)}
                role="presentation"
            >
                <ListItemExpandButton label="Toggle project" />

                <div className="flex flex-1 items-center py-1 group-data-[state='open']/project:border-none">
                    <div
                        aria-label={project.id?.toString() ?? project.name}
                        className="flex-1"
                        data-testid="project-item"
                    >
                        <div className="flex items-center gap-2">
                            {projectUrl ? (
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
                                <div onClick={(event) => event.stopPropagation()} role="presentation">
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
                                <CollapsibleTrigger className="group mr-2 flex shrink-0 items-center text-xs font-semibold whitespace-nowrap text-muted-foreground">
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

                        {menu}
                    </div>
                </div>
            </div>

            <CollapsibleContent className="mt-1 mr-3 mb-3 ml-11">
                <ProjectListItemTabs
                    actions={
                        activeTab === 'agents' ? (
                            <div onClick={(event) => event.stopPropagation()} role="presentation">
                                {agentsActions}
                            </div>
                        ) : activeTab === 'apps' ? (
                            <div onClick={(event) => event.stopPropagation()} role="presentation">
                                {appsActions}
                            </div>
                        ) : activeTab === 'dataSyncs' ? (
                            <div onClick={(event) => event.stopPropagation()} role="presentation">
                                {dataSyncsActions}
                            </div>
                        ) : (
                            tabActions
                        )
                    }
                    activeTab={activeTab ?? defaultTab}
                    agentCount={agentCount}
                    agentsContent={agentsContent}
                    appCount={appCount}
                    appsContent={appsContent}
                    dataSyncCount={dataSyncCount}
                    dataSyncsContent={dataSyncsContent}
                    deploymentsContent={deploymentsContent}
                    onTabChange={(tab) => onTabChange(tab)}
                    workflowCount={workflowCount}
                    workflowsContent={workflowsContent}
                />
            </CollapsibleContent>

            {dialogs}
        </>
    );
};

export default ProjectListItem;
