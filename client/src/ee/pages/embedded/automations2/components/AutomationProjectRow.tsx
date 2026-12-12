import Badge from '@/components/Badge/Badge';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {Collapsible, CollapsibleContent} from '@/components/ui/collapsible';
import AutomationProjectListItemPanel from '@/ee/pages/embedded/automations/components/automation-project-list/AutomationProjectListItemPanel';
import {AutomationProjectListItemTabType} from '@/ee/pages/embedded/automations/components/automation-project-list/AutomationProjectListItemTabs';
import {
    type AutomationProjectListItemActionsPropsI,
    useAutomationProjectListItemActions,
} from '@/ee/pages/embedded/automations/components/automation-project-list/useAutomationProjectListItemActions';
import {
    INTEGRATION_ROW_AREA_CLASS_NAMES,
    INTEGRATION_ROW_GRID_CLASS_NAME,
} from '@/ee/pages/embedded/integrations2/components/integrationRowGrid';
import {getProjectPublishState} from '@/pages/automation/projects2/utils/projectStatus';
import ListItemExpandButton from '@/shared/components/ListItemExpandButton';
import TagList from '@/shared/components/TagList';
import {LIST_ROW_DATA_ATTRIBUTE} from '@/shared/components/list2/listViewTransition';
import isCollapsibleRowClick, {
    ROW_INTERACTIVE_SELECTORS,
} from '@/shared/components/mcp-server/utils/isCollapsibleRowClick';
import {
    AutomationProjectConfigurationsQuery,
    AutomationProjectTagsQuery,
    AutomationProjectsQuery,
} from '@/shared/middleware/graphql';
import getCodeWorkflowLanguageLabel from '@/shared/util/codeWorkflowLanguage-utils';
import {format} from 'date-fns';
import {useMemo} from 'react';
import {twMerge} from 'tailwind-merge';

import {type AutomationProjectListEntryI} from '../utils/automationProjectListEntries';

const INTERACTIVE_SELECTORS = [...ROW_INTERACTIVE_SELECTORS, '[role="menu"]', 'textarea', '[role="dialog"]'];

const DATE_FORMAT = 'MMM d, yyyy';

const DATE_TIME_FORMAT = "MMM d, yyyy 'at' h:mm a";

type AutomationProjectType = AutomationProjectsQuery['automationProjects'][number];
type AutomationProjectConfigurationType =
    AutomationProjectConfigurationsQuery['automationProjectConfigurations'][number];
type EmbeddedTagType = AutomationProjectTagsQuery['automationProjectTags'][number];

interface AutomationProjectRowProps extends Omit<
    AutomationProjectListItemActionsPropsI,
    'onCreateConfiguration' | 'onPublishProject' | 'project'
> {
    activeTab?: AutomationProjectListItemTabType;
    dateKind: 'modified' | 'published';
    entry: AutomationProjectListEntryI;
    onCreateConfiguration: (project: AutomationProjectType) => void;
    onDeleteWorkflow: (workflowUuid: string) => void;
    onEditConfiguration: (project: AutomationProjectType, configuration: AutomationProjectConfigurationType) => void;
    onEditWorkflow: (workflow: AutomationProjectType['workflowTemplates'][number]) => void;
    onPublishProject: (project: AutomationProjectType) => void;
    onTabChange: (tab?: AutomationProjectListItemTabType) => void;
    onUpdateConfigurationVersion: (
        project: AutomationProjectType,
        configuration: AutomationProjectConfigurationType
    ) => void;
    onUpdateTags: (project: AutomationProjectType, tagNames: string[]) => void;
    tags: EmbeddedTagType[];
}

const pluralize = (count: number, singular: string) => `${count} ${singular}${count === 1 ? '' : 's'}`;

const AutomationProjectRow = ({
    activeTab,
    dateKind,
    entry,
    onCreateConfiguration,
    onCreateWorkflow,
    onDeleteWorkflow,
    onEditConfiguration,
    onEditProject,
    onEditProjectSource,
    onEditWorkflow,
    onImportWorkflow,
    onPublishProject,
    onSelectWorkflow,
    onTabChange,
    onUpdateConfigurationVersion,
    onUpdateTags,
    tags,
}: AutomationProjectRowProps) => {
    const project = entry.project;

    const {dialogs, menu} = useAutomationProjectListItemActions({
        onCreateConfiguration,
        onCreateWorkflow,
        onEditProject,
        onEditProjectSource,
        onImportWorkflow,
        onPublishProject: () => onPublishProject(project),
        onSelectWorkflow,
        project,
    });

    const updateTagsMutation = useMemo(
        () => ({
            mutate: (tagNames: string[]) => onUpdateTags(project, tagNames),
        }),
        [onUpdateTags, project]
    );

    const open = !!activeTab;
    const publishState = getProjectPublishState(entry);
    const workflowCount = project.workflowTemplates.length;
    const date = dateKind === 'published' ? entry.lastPublishedDate : entry.lastModifiedDate;
    const dateLabel = dateKind === 'published' ? 'Published' : 'Modified';

    const projectTags = tags
        .filter((tag) => project.tagIds.includes(tag.id))
        .map((tag) => ({id: undefined, name: tag.name}));

    const remainingTags = tags
        .filter((tag) => !project.tagIds.includes(tag.id))
        .map((tag) => ({id: undefined, name: tag.name}));

    const handleOpenChange = (nextOpen: boolean) => onTabChange(nextOpen ? (activeTab ?? 'workflows') : undefined);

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
            aria-label={project.name}
            className="border-b border-stroke-neutral-secondary bg-background last:border-b-0"
            data-automation-project-id={project.id}
            data-automation-project-name={project.name}
            style={{viewTransitionName: `automation-project-${project.id}`}}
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
                            INTEGRATION_ROW_GRID_CLASS_NAME,
                            'min-h-12 cursor-pointer py-2 @4xl/list2:py-1.5'
                        )}
                        onClick={(event) => {
                            if (isCollapsibleRowClick(event, INTERACTIVE_SELECTORS)) {
                                handleOpenChange(!open);
                            }
                        }}
                        role="presentation"
                    >
                        <div className={INTEGRATION_ROW_AREA_CLASS_NAMES.expand}>
                            <ListItemExpandButton className="mr-0" label={`Toggle ${project.name}`} />
                        </div>

                        <div
                            className={twMerge(
                                INTEGRATION_ROW_AREA_CLASS_NAMES.name,
                                'flex min-w-0 items-center gap-2 text-sm font-medium'
                            )}
                        >
                            {workflowCount > 0 ? (
                                <button
                                    className="min-w-0 truncate text-left underline-offset-4 hover:text-content-brand-primary hover:underline"
                                    data-interactive
                                    onClick={() => onSelectWorkflow(project.workflowTemplates[0].workflowUuid)}
                                    type="button"
                                >
                                    {projectName}
                                </button>
                            ) : (
                                projectName
                            )}

                            {project.codeWorkflowProject && (
                                <Badge
                                    label={
                                        getCodeWorkflowLanguageLabel(project.codeWorkflowLanguage ?? undefined) ??
                                        'Code'
                                    }
                                    styleType="secondary-filled"
                                    weight="semibold"
                                />
                            )}
                        </div>

                        <div
                            className={twMerge(
                                INTEGRATION_ROW_AREA_CLASS_NAMES.counts,
                                'truncate text-sm text-content-neutral-secondary tabular-nums'
                            )}
                        >
                            {`${pluralize(workflowCount, 'workflow')} · ${pluralize(project.configurationCount, 'configuration')}`}
                        </div>

                        <div
                            className={INTEGRATION_ROW_AREA_CLASS_NAMES.tags}
                            data-interactive
                            onClick={(event) => event.stopPropagation()}
                            role="presentation"
                        >
                            <TagList
                                getRequest={(_id, updatedTags) => updatedTags.map((tag) => tag.name)}
                                id={0}
                                remainingTags={remainingTags}
                                tags={projectTags}
                                updateTagsMutation={updateTagsMutation}
                            />
                        </div>

                        <div className={INTEGRATION_ROW_AREA_CLASS_NAMES.status}>
                            {publishState === 'neverPublished' && (
                                <Badge label="Never published" styleType="secondary-filled" weight="semibold" />
                            )}

                            {publishState === 'published' && (
                                <Badge
                                    className="border-transparent"
                                    label={`V${project.lastPublishedVersion} Published`}
                                    styleType="success-outline"
                                    weight="semibold"
                                />
                            )}

                            {publishState === 'unpublishedChanges' && (
                                <Badge
                                    label={`V${project.lastPublishedVersion} · Unpublished changes`}
                                    styleType="warning-filled"
                                    weight="semibold"
                                />
                            )}
                        </div>

                        <div className={INTEGRATION_ROW_AREA_CLASS_NAMES.date}>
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

                        <div className={INTEGRATION_ROW_AREA_CLASS_NAMES.menu}>{menu}</div>
                    </div>

                    <CollapsibleContent className="pr-3 pb-3 pl-12">
                        <div className="rounded-md border border-stroke-neutral-secondary bg-surface-neutral-primary p-3">
                            {open && (
                                <AutomationProjectListItemPanel
                                    activeTab={activeTab ?? 'workflows'}
                                    onCreateConfiguration={() => onCreateConfiguration(project)}
                                    onCreateWorkflow={onCreateWorkflow}
                                    onDeleteWorkflow={onDeleteWorkflow}
                                    onEditConfiguration={(configuration) => onEditConfiguration(project, configuration)}
                                    onEditWorkflow={onEditWorkflow}
                                    onImportWorkflow={onImportWorkflow}
                                    onPublishProject={() => onPublishProject(project)}
                                    onSelectWorkflow={onSelectWorkflow}
                                    onTabChange={onTabChange}
                                    onUpdateConfigurationVersion={(configuration) =>
                                        onUpdateConfigurationVersion(project, configuration)
                                    }
                                    project={project}
                                />
                            )}
                        </div>
                    </CollapsibleContent>
                </div>
            </Collapsible>

            {dialogs}
        </li>
    );
};

export default AutomationProjectRow;
