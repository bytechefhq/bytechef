import Badge from '@/components/Badge/Badge';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {CollapsibleTrigger} from '@/components/ui/collapsible';
import ListItemExpandButton from '@/shared/components/ListItemExpandButton';
import TagList from '@/shared/components/TagList';
import {AutomationProjectTagsQuery, AutomationProjectsQuery} from '@/shared/middleware/graphql';
import getCodeWorkflowLanguageLabel from '@/shared/util/codeWorkflowLanguage-utils';
import {MouseEvent, useCallback, useMemo, useRef} from 'react';
import {twMerge} from 'tailwind-merge';

import {useAutomationProjectListItemActions} from './useAutomationProjectListItemActions';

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
    const workflowsCollapsibleTriggerRef = useRef<HTMLButtonElement | null>(null);

    const {canManageSettings, dialogs, menu} = useAutomationProjectListItemActions({
        onCreateConfiguration,
        onCreateWorkflow,
        onEditProject,
        onEditProjectSource,
        onImportWorkflow,
        onPublishProject,
        onSelectWorkflow,
        project,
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

                        {menu}
                    </div>
                </div>
            </div>

            {dialogs}
        </>
    );
};

export default AutomationProjectListItem;
