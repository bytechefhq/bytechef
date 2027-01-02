import Badge from '@/components/Badge/Badge';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {Collapsible, CollapsibleContent, CollapsibleTrigger} from '@/components/ui/collapsible';
import ListItemExpandButton from '@/shared/components/ListItemExpandButton';
import {AutomationProjectConfigurationsQuery, AutomationProjectsQuery} from '@/shared/middleware/graphql';
import {FolderIcon} from 'lucide-react';
import {MouseEvent, useCallback, useRef} from 'react';
import {twMerge} from 'tailwind-merge';

import AutomationProjectConfigurationWorkflowList from './AutomationProjectConfigurationWorkflowList';
import {useAutomationProjectConfigurationListItemActions} from './useAutomationProjectConfigurationListItemActions';

type AutomationProjectConfigurationType =
    AutomationProjectConfigurationsQuery['automationProjectConfigurations'][number];
type AutomationProjectType = AutomationProjectsQuery['automationProjects'][number];

interface AutomationProjectConfigurationListItemProps {
    configuration: AutomationProjectConfigurationType;
    configurations?: AutomationProjectConfigurationType[];
    divided?: boolean;
    onEdit: (configuration: AutomationProjectConfigurationType) => void;
    onUpdateVersion: (configuration: AutomationProjectConfigurationType) => void;
    project: AutomationProjectType;
    showOpenInProject?: boolean;
    showProjectName?: boolean;
}

const AutomationProjectConfigurationListItem = ({
    configuration,
    configurations = [],
    divided = false,
    onEdit,
    onUpdateVersion,
    project,
    showOpenInProject = false,
    showProjectName = false,
}: AutomationProjectConfigurationListItemProps) => {
    const workflowsCollapsibleTriggerRef = useRef<HTMLButtonElement | null>(null);

    const {dialogs, enabledSwitch, menu, newerVersionAvailable} = useAutomationProjectConfigurationListItemActions({
        configuration,
        configurations,
        onEdit,
        onUpdateVersion,
        project,
    });

    const workflowCount = configuration.workflows.length;

    const lastExecutionDate = configuration.lastExecutionDate ? new Date(configuration.lastExecutionDate) : undefined;

    const handleConfigurationListItemClick = useCallback((event: MouseEvent) => {
        const target = event.target as HTMLElement;

        const interactiveSelectors = [
            '[data-interactive]',
            '[role="menuitem"]',
            '[role="menu"]',
            '[role="switch"]',
            '[data-radix-dropdown-menu-trigger]',
            '[data-radix-collapsible-trigger]',
        ].join(', ');

        if (target.closest(interactiveSelectors) || workflowsCollapsibleTriggerRef.current?.contains(target)) {
            return;
        }

        workflowsCollapsibleTriggerRef.current?.click();
    }, []);

    return (
        <Collapsible
            className={divided ? undefined : 'rounded border border-border/50'}
            data-automation-configuration=""
            defaultOpen={workflowCount > 0}
        >
            <div
                className={twMerge(
                    'flex w-full items-center justify-between rounded-md px-3 hover:bg-surface-neutral-primary-hover',
                    workflowCount > 0 && 'cursor-pointer'
                )}
                onClick={handleConfigurationListItemClick}
                role="presentation"
            >
                <ListItemExpandButton hidden={workflowCount === 0} label="Toggle configuration" />

                <div className="flex flex-1 items-center py-1">
                    <div className="flex-1">
                        <div className="flex items-center gap-2">
                            <span className="text-base font-semibold text-content-neutral-primary">
                                {configuration.name}
                            </span>
                        </div>

                        <div className="mt-1 flex min-h-6 items-center">
                            {showProjectName && (
                                <span className="mr-4 flex items-center gap-1 text-xs font-semibold text-muted-foreground">
                                    <FolderIcon aria-hidden="true" className="size-4 shrink-0" />

                                    {project.name}
                                </span>
                            )}

                            <CollapsibleTrigger
                                className="group/configuration mr-4 flex items-center text-xs font-semibold text-muted-foreground"
                                disabled={workflowCount === 0}
                                ref={workflowsCollapsibleTriggerRef}
                            >
                                <span className="mr-1">
                                    {workflowCount === 1 ? '1 workflow' : `${workflowCount} workflows`}
                                </span>
                            </CollapsibleTrigger>
                        </div>
                    </div>

                    <div className="flex items-center justify-end gap-x-6 [&>:last-child]:-ml-3">
                        {!configuration.automationHubVisible && (
                            <Badge label="Hidden from hub" styleType="secondary-outline" />
                        )}

                        {newerVersionAvailable && <Badge label="Newer version available" styleType="warning-filled" />}

                        <Tooltip>
                            <TooltipTrigger asChild>
                                <Badge
                                    label={`V${configuration.projectVersion}`}
                                    styleType="secondary-filled"
                                    weight="semibold"
                                />
                            </TooltipTrigger>

                            <TooltipContent>The project version released to this environment</TooltipContent>
                        </Tooltip>

                        <div className="flex min-w-52 flex-col items-end gap-y-1 *:flex *:min-h-6 *:items-center">
                            <div className="flex items-center">{enabledSwitch}</div>

                            <Tooltip>
                                <TooltipTrigger className="flex items-center text-sm text-content-neutral-secondary">
                                    {lastExecutionDate ? (
                                        <span className="text-xs">
                                            {`Executed at ${lastExecutionDate.toLocaleDateString()} ${lastExecutionDate.toLocaleTimeString()}`}
                                        </span>
                                    ) : (
                                        <span className="text-xs">No executions</span>
                                    )}
                                </TooltipTrigger>

                                <TooltipContent side="left">Last Execution Date</TooltipContent>
                            </Tooltip>
                        </div>

                        {menu}
                    </div>
                </div>
            </div>

            <CollapsibleContent className="pl-8">
                <AutomationProjectConfigurationWorkflowList
                    configuration={configuration}
                    project={project}
                    showOpenInProject={showOpenInProject}
                />
            </CollapsibleContent>

            {dialogs}
        </Collapsible>
    );
};

export default AutomationProjectConfigurationListItem;
