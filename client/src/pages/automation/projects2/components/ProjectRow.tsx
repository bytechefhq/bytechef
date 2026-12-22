import Badge from '@/components/Badge/Badge';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {Collapsible, CollapsibleContent} from '@/components/ui/collapsible';
import ProjectListItemTabs, {
    ProjectListItemTabType,
} from '@/pages/automation/projects/components/project-list/ProjectListItemTabs';
import {useProjectListItemActions} from '@/pages/automation/projects/components/project-list/useProjectListItemActions';
import ListItemExpandButton from '@/shared/components/ListItemExpandButton';
import RowTagList from '@/shared/components/RowTagList';
import TruncatedText from '@/shared/components/TruncatedText';
import {LIST_ROW_DATA_ATTRIBUTE} from '@/shared/components/list2/listViewTransition';
import isCollapsibleRowClick, {
    ROW_INTERACTIVE_SELECTORS,
} from '@/shared/components/mcp-server/utils/isCollapsibleRowClick';
import {ProjectGitConfigurationI} from '@/shared/edition/project-git/projectGitApi';
import {Project, Tag} from '@/shared/middleware/automation/configuration';
import getCodeWorkflowLanguageLabel, {isJavaCodeWorkflow} from '@/shared/util/codeWorkflowLanguage-utils';
import {format} from 'date-fns';
import {ReactNode} from 'react';
import {Link} from 'react-router-dom';
import {twMerge} from 'tailwind-merge';

import {getProjectPublishState} from '../utils/projectStatus';
import {PROJECT_ROW_AREA_CLASS_NAMES, PROJECT_ROW_GRID_CLASS_NAME} from './projectRowGrid';

const INTERACTIVE_SELECTORS = [...ROW_INTERACTIVE_SELECTORS, '[role="menu"]', 'textarea', '[role="dialog"]'];

const DATE_FORMAT = 'MMM d, yyyy';

const DATE_TIME_FORMAT = "MMM d, yyyy 'at' h:mm a";

export type ProjectRowDateKindType = 'modified' | 'published';

interface ProjectRowProps {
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
    dateKind: ProjectRowDateKindType;
    defaultTab?: ProjectListItemTabType;
    deploymentsContent: ReactNode;
    firstAgentPath?: string;
    firstAppPath?: string;
    firstDataSyncPath?: string;
    onTabChange: (tab?: ProjectListItemTabType, expandedProjectDeploymentId?: number) => void;
    project: Project;
    projectGitConfiguration?: ProjectGitConfigurationI;
    remainingTags?: Tag[];
    titleLinked?: boolean;
    workflowsContent: ReactNode;
}

const pluralize = (count: number, singular: string) => `${count} ${singular}${count === 1 ? '' : 's'}`;

const ProjectRow = ({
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
    dateKind,
    defaultTab = 'workflows',
    deploymentsContent,
    firstAgentPath,
    firstAppPath,
    firstDataSyncPath,
    onTabChange,
    project,
    projectGitConfiguration,
    remainingTags,
    titleLinked = true,
    workflowsContent,
}: ProjectRowProps) => {
    const {canEditProject, deploymentDialogOpen, dialogs, menu, tabActions, updateProjectTagsMutation} =
        useProjectListItemActions({
            activeTab,
            onTabChange,
            project,
            projectGitConfiguration,
        });

    const open = !!activeTab;
    const publishState = getProjectPublishState(project);
    const workflowCount = project.projectWorkflowIds?.length ?? 0;
    const deploymentCount = project.developmentDeploymentCount;
    const showWorkflowCount = workflowCount > 0 || (agentCount === 0 && dataSyncCount === 0 && !appCount);

    const contents = [
        showWorkflowCount && pluralize(workflowCount, 'workflow'),
        agentCount > 0 && pluralize(agentCount, 'agent'),
        dataSyncCount > 0 && pluralize(dataSyncCount, 'data sync'),
        !!appCount && pluralize(appCount, 'app'),
        deploymentCount !== undefined && pluralize(deploymentCount, 'deployment'),
    ].filter((content) => content !== false);

    const javaCodeWorkflow = isJavaCodeWorkflow(project.codeWorkflow, project.codeWorkflowLanguage);
    const projectUrl =
        workflowCount > 0
            ? javaCodeWorkflow
                ? undefined
                : `/automation/projects/${project.id}/project-workflows/${project.projectWorkflowIds?.[0]}`
            : (firstAgentPath ?? firstDataSyncPath ?? firstAppPath);
    const publishedVersion = project.lastProjectVersion ? project.lastProjectVersion - 1 : undefined;
    const date = dateKind === 'published' ? project.lastPublishedDate : project.lastModifiedDate;
    const dateLabel = dateKind === 'published' ? 'Published' : 'Modified';

    const handleOpenChange = (nextOpen: boolean) => onTabChange(nextOpen ? (activeTab ?? defaultTab) : undefined);

    const projectName = project.description ? (
        <Tooltip>
            <TooltipTrigger asChild>
                <span className="truncate">{project.name}</span>
            </TooltipTrigger>

            <TooltipContent>{project.description}</TooltipContent>
        </Tooltip>
    ) : (
        <span className="truncate">{project.name}</span>
    );

    return (
        <li
            className="border-b border-stroke-neutral-secondary bg-background last:border-b-0"
            data-project-id={project.id}
            style={{viewTransitionName: `project-${project.id}`}}
            {...{[LIST_ROW_DATA_ATTRIBUTE]: ''}}
        >
            <Collapsible onOpenChange={handleOpenChange} open={open}>
                <div
                    className={twMerge(
                        'group/list-row transition-colors',
                        open
                            ? 'bg-surface-neutral-secondary/20 dark:bg-surface-neutral-secondary/15'
                            : 'hover:bg-surface-neutral-primary-hover'
                    )}
                >
                    <div
                        className={twMerge(
                            PROJECT_ROW_GRID_CLASS_NAME,
                            'min-h-12 cursor-pointer py-2 @4xl/list2:py-1.5'
                        )}
                        onClick={(event) => {
                            if (!deploymentDialogOpen && isCollapsibleRowClick(event, INTERACTIVE_SELECTORS)) {
                                handleOpenChange(!open);
                            }
                        }}
                        role="presentation"
                    >
                        <div className={PROJECT_ROW_AREA_CLASS_NAMES.expand}>
                            <ListItemExpandButton className="mr-0" label={`Toggle ${project.name}`} />
                        </div>

                        <div
                            className={twMerge(
                                PROJECT_ROW_AREA_CLASS_NAMES.name,
                                'flex min-w-0 items-center gap-2 text-sm font-medium'
                            )}
                        >
                            {titleLinked && projectUrl ? (
                                <Link
                                    className="min-w-0 truncate underline-offset-4 hover:text-content-brand-primary hover:underline"
                                    to={projectUrl}
                                >
                                    {projectName}
                                </Link>
                            ) : (
                                projectName
                            )}

                            {project.codeWorkflow && (
                                <Badge
                                    label={getCodeWorkflowLanguageLabel(project.codeWorkflowLanguage) ?? 'Code'}
                                    styleType="secondary-filled"
                                    weight="semibold"
                                />
                            )}
                        </div>

                        <TruncatedText
                            className={twMerge(
                                PROJECT_ROW_AREA_CLASS_NAMES.counts,
                                'text-sm text-content-neutral-secondary tabular-nums'
                            )}
                            text={contents.join(' · ')}
                        />

                        <div
                            className={PROJECT_ROW_AREA_CLASS_NAMES.tags}
                            data-interactive
                            onClick={(event) => event.stopPropagation()}
                            role="presentation"
                        >
                            {project.id !== undefined && (
                                <RowTagList
                                    editable={canEditProject}
                                    itemId={project.id}
                                    itemName={project.name}
                                    remainingTags={remainingTags}
                                    tags={project.tags ?? []}
                                    updateTagsMutation={updateProjectTagsMutation}
                                />
                            )}
                        </div>

                        <div className={PROJECT_ROW_AREA_CLASS_NAMES.status}>
                            {publishState === 'neverPublished' && (
                                <Badge label="Never published" styleType="secondary-filled" weight="semibold" />
                            )}

                            {publishState === 'published' && (
                                <Badge
                                    className="border-transparent"
                                    label={`V${publishedVersion} Published`}
                                    styleType="success-outline"
                                    weight="semibold"
                                />
                            )}

                            {publishState === 'unpublishedChanges' && (
                                <Badge
                                    label={`V${publishedVersion} · Unpublished changes`}
                                    styleType="warning-filled"
                                    weight="semibold"
                                />
                            )}
                        </div>

                        <div className={PROJECT_ROW_AREA_CLASS_NAMES.date}>
                            {date ? (
                                <Tooltip>
                                    <TooltipTrigger asChild>
                                        <span
                                            className="cursor-default text-sm whitespace-nowrap text-content-neutral-secondary tabular-nums"
                                            data-interactive
                                        >
                                            <span className="sr-only">{dateLabel} </span>

                                            {format(date, DATE_FORMAT)}
                                        </span>
                                    </TooltipTrigger>

                                    <TooltipContent>{`${dateLabel} ${format(date, DATE_TIME_FORMAT)}`}</TooltipContent>
                                </Tooltip>
                            ) : (
                                <span className="text-sm text-content-neutral-secondary">—</span>
                            )}
                        </div>

                        <div className={PROJECT_ROW_AREA_CLASS_NAMES.menu}>{menu}</div>
                    </div>

                    <CollapsibleContent className="pr-1.5 pb-1.5 pl-12">
                        <div className="rounded-md border border-stroke-neutral-secondary bg-surface-neutral-primary py-3 pr-1.5 pl-3">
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
                        </div>
                    </CollapsibleContent>
                </div>
            </Collapsible>

            {dialogs}
        </li>
    );
};

export default ProjectRow;
