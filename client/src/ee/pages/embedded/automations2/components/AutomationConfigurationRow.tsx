import Badge from '@/components/Badge/Badge';
import Button from '@/components/Button/Button';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {Collapsible} from '@/components/ui/collapsible';
import AutomationProjectConfigurationWorkflowList from '@/ee/pages/embedded/automations/components/automation-project-configuration-list/AutomationProjectConfigurationWorkflowList';
import {useAutomationProjectConfigurationListItemActions} from '@/ee/pages/embedded/automations/components/automation-project-configuration-list/useAutomationProjectConfigurationListItemActions';
import {
    CONFIGURATION_ROW_AREA_CLASS_NAMES,
    CONFIGURATION_ROW_GRID_CLASS_NAME,
} from '@/ee/pages/embedded/integration-instance-configurations2/components/configurationRowGrid';
import ListItemExpandButton from '@/shared/components/ListItemExpandButton';
import ListRowWorkflowsPanel from '@/shared/components/list2/ListRowWorkflowsPanel';
import isCollapsibleRowClick, {
    ROW_INTERACTIVE_SELECTORS,
} from '@/shared/components/mcp-server/utils/isCollapsibleRowClick';
import {AutomationProjectConfigurationsQuery, AutomationProjectsQuery} from '@/shared/middleware/graphql';
import {format} from 'date-fns';
import {twMerge} from 'tailwind-merge';

const INTERACTIVE_SELECTORS = [...ROW_INTERACTIVE_SELECTORS, '[role="menu"]', '[role="switch"]', '[role="dialog"]'];

const DATE_FORMAT = 'MMM d, yyyy';

const DATE_TIME_FORMAT = "MMM d, yyyy 'at' h:mm a";

type AutomationProjectConfigurationType =
    AutomationProjectConfigurationsQuery['automationProjectConfigurations'][number];
type AutomationProjectType = AutomationProjectsQuery['automationProjects'][number];

interface AutomationConfigurationRowProps {
    configuration: AutomationProjectConfigurationType;
    configurations: AutomationProjectConfigurationType[];
    onEdit: (configuration: AutomationProjectConfigurationType) => void;
    onOpenChange: (open: boolean) => void;
    onUpdateVersion: (configuration: AutomationProjectConfigurationType) => void;
    open: boolean;
    project: AutomationProjectType;
}

const pluralize = (count: number, singular: string) => `${count} ${singular}${count === 1 ? '' : 's'}`;

const AutomationConfigurationRow = ({
    configuration,
    configurations,
    onEdit,
    onOpenChange,
    onUpdateVersion,
    open,
    project,
}: AutomationConfigurationRowProps) => {
    const {dialogs, enabledSwitch, menu, newerVersionAvailable} = useAutomationProjectConfigurationListItemActions({
        configuration,
        configurations,
        onEdit,
        onUpdateVersion,
        project,
    });

    const workflowCount = configuration.workflows.length;
    const enabledWorkflowCount = configuration.workflows.filter((workflow) => workflow.enabled).length;
    const isExpandable = workflowCount > 0;
    const expanded = open && isExpandable;

    return (
        <li
            className={twMerge('border-b border-stroke-neutral-secondary last:border-b-0', expanded && 'border-b-0')}
            data-automation-configuration-id={configuration.id}
        >
            <Collapsible onOpenChange={onOpenChange} open={expanded}>
                <div
                    className={twMerge(
                        'group/list-row transition-colors',
                        !expanded && 'hover:bg-surface-neutral-primary-hover'
                    )}
                >
                    <div
                        className={twMerge(
                            CONFIGURATION_ROW_GRID_CLASS_NAME,
                            'min-h-12 py-2 pr-0 @4xl/list2:py-1.5',
                            isExpandable && 'cursor-pointer'
                        )}
                        onClick={
                            isExpandable
                                ? (event) => {
                                      if (isCollapsibleRowClick(event, INTERACTIVE_SELECTORS)) {
                                          onOpenChange(!open);
                                      }
                                  }
                                : undefined
                        }
                        role="presentation"
                    >
                        <div className={CONFIGURATION_ROW_AREA_CLASS_NAMES.expand}>
                            {isExpandable && (
                                <ListItemExpandButton className="mr-0" label={`Toggle ${configuration.name}`} />
                            )}
                        </div>

                        <div className={twMerge(CONFIGURATION_ROW_AREA_CLASS_NAMES.name, 'flex min-w-0')}>
                            <span
                                className={twMerge(
                                    'truncate text-sm font-medium',
                                    !configuration.enabled && 'text-content-neutral-secondary'
                                )}
                            >
                                {configuration.name}
                            </span>
                        </div>

                        <div
                            className={twMerge(
                                CONFIGURATION_ROW_AREA_CLASS_NAMES.workflows,
                                'truncate text-sm text-content-neutral-secondary tabular-nums'
                            )}
                        >
                            {workflowCount === enabledWorkflowCount
                                ? pluralize(workflowCount, 'workflow')
                                : `${enabledWorkflowCount} of ${pluralize(workflowCount, 'workflow')}`}
                        </div>

                        <div className={CONFIGURATION_ROW_AREA_CLASS_NAMES.tags}>
                            {!configuration.automationHubVisible && (
                                <Badge label="Hidden from hub" styleType="secondary-outline" />
                            )}
                        </div>

                        <div className={CONFIGURATION_ROW_AREA_CLASS_NAMES.version}>
                            <Badge
                                label={`V${configuration.projectVersion}`}
                                styleType="secondary-filled"
                                weight="semibold"
                            />

                            {newerVersionAvailable && (
                                <Button
                                    aria-label={`Update ${configuration.name} to V${project.lastPublishedVersion}`}
                                    className="h-auto rounded-full bg-surface-warning-secondary px-2 py-0.5 text-xs font-semibold text-content-warning-primary hover:bg-surface-warning-secondary-hover active:bg-surface-warning-secondary-active"
                                    label={`V${project.lastPublishedVersion} available`}
                                    onClick={() => onUpdateVersion(configuration)}
                                    size="sm"
                                    title="Update to the latest published version"
                                    variant="secondary"
                                />
                            )}
                        </div>

                        <div className={CONFIGURATION_ROW_AREA_CLASS_NAMES.lastRun}>
                            {configuration.lastExecutionDate ? (
                                <Tooltip>
                                    <TooltipTrigger asChild>
                                        <span
                                            className="cursor-default text-sm whitespace-nowrap text-content-neutral-secondary tabular-nums"
                                            data-interactive
                                        >
                                            <span className="sr-only">Last run </span>

                                            {format(configuration.lastExecutionDate, DATE_FORMAT)}
                                        </span>
                                    </TooltipTrigger>

                                    <TooltipContent>{`Last run ${format(configuration.lastExecutionDate, DATE_TIME_FORMAT)}`}</TooltipContent>
                                </Tooltip>
                            ) : (
                                <span className="text-sm text-content-neutral-secondary">No runs</span>
                            )}
                        </div>

                        <div className={CONFIGURATION_ROW_AREA_CLASS_NAMES.switch}>{enabledSwitch}</div>

                        <div className={CONFIGURATION_ROW_AREA_CLASS_NAMES.menu}>{menu}</div>
                    </div>

                    {isExpandable && (
                        <ListRowWorkflowsPanel embedded>
                            <AutomationProjectConfigurationWorkflowList
                                configuration={configuration}
                                hideTitle
                                project={project}
                                showOpenInProject
                            />
                        </ListRowWorkflowsPanel>
                    )}
                </div>
            </Collapsible>

            {dialogs}
        </li>
    );
};

export default AutomationConfigurationRow;
