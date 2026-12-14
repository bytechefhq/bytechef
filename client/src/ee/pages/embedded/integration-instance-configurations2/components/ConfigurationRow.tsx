import Badge from '@/components/Badge/Badge';
import Button from '@/components/Button/Button';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {Collapsible, CollapsibleContent} from '@/components/ui/collapsible';
import {useIntegrationInstanceConfigurationListItemActions} from '@/ee/pages/embedded/integration-instance-configurations/components/integration-instance-configuration-list/useIntegrationInstanceConfigurationListItemActions';
import IntegrationInstanceConfigurationWorkflowList from '@/ee/pages/embedded/integration-instance-configurations/components/integration-instance-configuration-workflow-list/IntegrationInstanceConfigurationWorkflowList';
import {IntegrationInstanceConfiguration, Tag} from '@/ee/shared/middleware/embedded/configuration';
import ListItemExpandButton from '@/shared/components/ListItemExpandButton';
import TagList from '@/shared/components/TagList';
import {LIST_ROW_DATA_ATTRIBUTE} from '@/shared/components/list2/listViewTransition';
import isCollapsibleRowClick, {
    ROW_INTERACTIVE_SELECTORS,
} from '@/shared/components/mcp-server/utils/isCollapsibleRowClick';
import {LIST_ROW_ARRIVED_CLASS_NAME} from '@/shared/hooks/useListArrival';
import {ComponentDefinitionBasic, TaskDispatcherDefinition} from '@/shared/middleware/platform/configuration';
import {format} from 'date-fns';
import {twMerge} from 'tailwind-merge';

import {getConfigurationLastExecutionDate, isConfigurationUpdateAvailable} from '../utils/configurationStatus';
import {CONFIGURATION_ROW_AREA_CLASS_NAMES, CONFIGURATION_ROW_GRID_CLASS_NAME} from './configurationRowGrid';

const INTERACTIVE_SELECTORS = [...ROW_INTERACTIVE_SELECTORS, '[role="menu"]', '[role="switch"]', '[role="dialog"]'];

const DATE_FORMAT = 'MMM d, yyyy';

const DATE_TIME_FORMAT = "MMM d, yyyy 'at' h:mm a";

interface ConfigurationRowProps {
    arrived?: boolean;
    componentDefinitions?: ComponentDefinitionBasic[];
    configuration: IntegrationInstanceConfiguration;
    embedded?: boolean;
    latestPublishedVersion?: number;
    mcpWorkflowIds?: Set<string>;
    nested?: boolean;
    onOpenChange: (open: boolean) => void;
    open: boolean;
    remainingTags?: Tag[];
    taskDispatcherDefinitions?: TaskDispatcherDefinition[];
}

const pluralize = (count: number, singular: string) => `${count} ${singular}${count === 1 ? '' : 's'}`;

const ConfigurationRow = ({
    arrived = false,
    componentDefinitions,
    configuration,
    embedded = false,
    latestPublishedVersion,
    mcpWorkflowIds,
    nested = false,
    onOpenChange,
    open,
    remainingTags,
    taskDispatcherDefinitions,
}: ConfigurationRowProps) => {
    const {
        dialogs,
        enabledSwitch,
        menu,
        openUpdateIntegrationVersion,
        updateIntegrationInstanceConfigurationTagsMutation,
    } = useIntegrationInstanceConfigurationListItemActions(configuration);

    const configurationWorkflows = configuration.integrationInstanceConfigurationWorkflows ?? [];
    const enabledWorkflowCount = configurationWorkflows.filter(
        (configurationWorkflow) => configurationWorkflow.enabled
    ).length;
    const lastExecutionDate = getConfigurationLastExecutionDate(configuration);
    const updateAvailable = isConfigurationUpdateAvailable(configuration, latestPublishedVersion);
    const integration = configuration.integration;
    const isExpandable =
        configurationWorkflows.length > 0 &&
        configuration.integrationId !== undefined &&
        configuration.integrationVersion !== undefined &&
        !!integration;

    const configurationName = configuration.description ? (
        <Tooltip>
            <TooltipTrigger asChild>
                <span className="truncate">{configuration.name}</span>
            </TooltipTrigger>

            <TooltipContent>{configuration.description}</TooltipContent>
        </Tooltip>
    ) : (
        <span className="truncate">{configuration.name}</span>
    );

    return (
        <li
            className={twMerge(
                'border-b border-stroke-neutral-secondary last:border-b-0',
                !embedded && 'bg-background',
                embedded && open && isExpandable && 'border-b-0'
            )}
            data-configuration-id={configuration.id}
            data-list-arrival={arrived || undefined}
            style={{viewTransitionName: `integration-configuration-${configuration.id}`}}
            {...{[LIST_ROW_DATA_ATTRIBUTE]: ''}}
        >
            <Collapsible onOpenChange={onOpenChange} open={open && isExpandable}>
                <div
                    className={twMerge(
                        'group/list-row transition-colors',
                        open && isExpandable
                            ? !embedded && 'bg-surface-neutral-secondary/20 dark:bg-surface-neutral-secondary/15'
                            : 'hover:bg-surface-neutral-primary-hover',
                        arrived && LIST_ROW_ARRIVED_CLASS_NAME
                    )}
                >
                    <div
                        className={twMerge(
                            CONFIGURATION_ROW_GRID_CLASS_NAME,
                            'min-h-12 py-2 @4xl/list2:py-1.5',
                            embedded && 'pr-0',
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

                        <div className={twMerge(CONFIGURATION_ROW_AREA_CLASS_NAMES.name, 'flex min-w-0 flex-col')}>
                            <span
                                className={twMerge(
                                    'flex min-w-0 text-sm font-medium',
                                    !configuration.enabled && 'text-content-neutral-secondary'
                                )}
                            >
                                {configurationName}
                            </span>

                            {!nested && integration && (
                                <span className="truncate text-xs text-content-neutral-secondary">
                                    {integration.name}
                                </span>
                            )}
                        </div>

                        <div
                            className={twMerge(
                                CONFIGURATION_ROW_AREA_CLASS_NAMES.workflows,
                                'truncate text-sm text-content-neutral-secondary tabular-nums'
                            )}
                        >
                            {configurationWorkflows.length === enabledWorkflowCount
                                ? pluralize(configurationWorkflows.length, 'workflow')
                                : `${enabledWorkflowCount} of ${pluralize(configurationWorkflows.length, 'workflow')}`}
                        </div>

                        <div
                            className={CONFIGURATION_ROW_AREA_CLASS_NAMES.tags}
                            data-interactive
                            onClick={(event) => event.stopPropagation()}
                            role="presentation"
                        >
                            {configuration.tags && configuration.id !== undefined && (
                                <TagList
                                    getRequest={(id, tags) => ({
                                        id: id!,
                                        updateTagsRequest: {tags: tags || []},
                                    })}
                                    id={configuration.id}
                                    remainingTags={remainingTags}
                                    tags={configuration.tags}
                                    updateTagsMutation={updateIntegrationInstanceConfigurationTagsMutation}
                                />
                            )}
                        </div>

                        <div className={CONFIGURATION_ROW_AREA_CLASS_NAMES.version}>
                            <Badge
                                label={`V${configuration.integrationVersion}`}
                                styleType="secondary-filled"
                                weight="semibold"
                            />

                            {updateAvailable && (
                                <Button
                                    aria-label={`Update ${configuration.name} to V${latestPublishedVersion}`}
                                    className="h-auto rounded-full bg-surface-warning-secondary px-2 py-0.5 text-xs font-semibold text-content-warning-primary hover:bg-surface-warning-secondary-hover active:bg-surface-warning-secondary-active"
                                    label={`V${latestPublishedVersion} available`}
                                    onClick={openUpdateIntegrationVersion}
                                    size="sm"
                                    title="Update to the latest published version"
                                    variant="secondary"
                                />
                            )}
                        </div>

                        <div className={CONFIGURATION_ROW_AREA_CLASS_NAMES.lastRun}>
                            {lastExecutionDate ? (
                                <Tooltip>
                                    <TooltipTrigger asChild>
                                        <span
                                            className="cursor-default text-sm whitespace-nowrap text-content-neutral-secondary tabular-nums"
                                            data-interactive
                                        >
                                            <span className="sr-only">Last run </span>

                                            {format(lastExecutionDate, DATE_FORMAT)}
                                        </span>
                                    </TooltipTrigger>

                                    <TooltipContent>{`Last run ${format(lastExecutionDate, DATE_TIME_FORMAT)}`}</TooltipContent>
                                </Tooltip>
                            ) : (
                                <span className="text-sm text-content-neutral-secondary">No runs</span>
                            )}
                        </div>

                        <div className={CONFIGURATION_ROW_AREA_CLASS_NAMES.switch}>{enabledSwitch}</div>

                        <div className={CONFIGURATION_ROW_AREA_CLASS_NAMES.menu}>{menu}</div>
                    </div>

                    {isExpandable && (
                        <CollapsibleContent className={embedded ? '-mr-1.5 pb-1.5 pl-12' : 'pr-1.5 pb-1.5 pl-12'}>
                            <div
                                className={twMerge(
                                    'rounded-md border border-stroke-neutral-secondary bg-surface-neutral-primary py-2 pr-1.5 pl-3',
                                    embedded ? 'rounded-r-none border-r-0 [&_li]:pr-0' : '[&_li]:pr-1.5'
                                )}
                            >
                                <IntegrationInstanceConfigurationWorkflowList
                                    componentDefinitions={componentDefinitions}
                                    componentName={integration.componentName}
                                    hideTitle
                                    integrationId={configuration.integrationId!}
                                    integrationInstanceConfigurationId={configuration.id!}
                                    integrationInstanceConfigurationName={configuration.name}
                                    integrationInstanceConfigurationWorkflows={configurationWorkflows}
                                    integrationVersion={configuration.integrationVersion!}
                                    mcpWorkflowIds={mcpWorkflowIds}
                                    showOpenInIntegration
                                    taskDispatcherDefinitions={taskDispatcherDefinitions}
                                />
                            </div>
                        </CollapsibleContent>
                    )}
                </div>
            </Collapsible>

            {dialogs}
        </li>
    );
};

export default ConfigurationRow;
