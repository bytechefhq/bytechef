import Badge from '@/components/Badge/Badge';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {CollapsibleTrigger} from '@/components/ui/collapsible';
import {IntegrationInstanceConfiguration, Tag} from '@/ee/shared/middleware/embedded/configuration';
import ListItemExpandButton from '@/shared/components/ListItemExpandButton';
import TagList from '@/shared/components/TagList';
import {useCallback, useMemo, useRef} from 'react';
import InlineSVG from 'react-inlinesvg';

import {useIntegrationInstanceConfigurationListItemActions} from './useIntegrationInstanceConfigurationListItemActions';

interface IntegrationInstanceConfigurationListItemProps {
    integrationInstanceConfiguration: IntegrationInstanceConfiguration;
    remainingTags?: Tag[];
    showIntegrationIcon?: boolean;
    showTags?: boolean;
}

const IntegrationInstanceConfigurationListItem = ({
    integrationInstanceConfiguration,
    remainingTags,
    showIntegrationIcon = true,
    showTags = true,
}: IntegrationInstanceConfigurationListItemProps) => {
    const workflowsCollapsibleTriggerRef = useRef<HTMLButtonElement | null>(null);

    const {
        canEditConfiguration,
        dialogs,
        enabledSwitch,
        menu,
        newerVersionAvailable,
        updateIntegrationInstanceConfigurationTagsMutation,
    } = useIntegrationInstanceConfigurationListItemActions(integrationInstanceConfiguration);

    const workflowCount = integrationInstanceConfiguration.integrationInstanceConfigurationWorkflows?.length ?? 0;

    const lastExecutionDate = useMemo(
        () =>
            (integrationInstanceConfiguration.integrationInstanceConfigurationWorkflows ?? []).reduce<Date | undefined>(
                (latestExecutionDate, integrationInstanceConfigurationWorkflow) => {
                    const workflowLastExecutionDate = integrationInstanceConfigurationWorkflow.lastExecutionDate;

                    if (!workflowLastExecutionDate) {
                        return latestExecutionDate;
                    }

                    return !latestExecutionDate || workflowLastExecutionDate > latestExecutionDate
                        ? workflowLastExecutionDate
                        : latestExecutionDate;
                },
                undefined
            ),
        [integrationInstanceConfiguration.integrationInstanceConfigurationWorkflows]
    );

    const handleIntegrationInstanceConfigurationListItemClick = useCallback((event: React.MouseEvent) => {
        const target = event.target as HTMLElement;

        const interactiveSelectors = [
            '[data-interactive]',
            '[role="menuitem"]',
            '[role="menu"]',
            '[data-radix-dropdown-menu-trigger]',
            '[data-radix-collapsible-trigger]',
            'button',
            'input',
            'svg',
        ].join(', ');

        if (target.closest(interactiveSelectors)) {
            return;
        }

        if (workflowsCollapsibleTriggerRef.current?.contains(target)) {
            return;
        }

        workflowsCollapsibleTriggerRef.current?.click();
    }, []);

    return (
        <>
            <div
                className="flex w-full cursor-pointer items-center justify-between rounded-md px-3 hover:bg-surface-neutral-primary-hover"
                onClick={(event) => handleIntegrationInstanceConfigurationListItemClick(event)}
                role="presentation"
            >
                <ListItemExpandButton hidden={workflowCount === 0} label="Toggle instance configuration" />

                <div className="flex flex-1 items-center py-1 group-data-[state='open']:border-none">
                    <div className="flex-1">
                        <div className="flex items-center justify-between">
                            <div className="flex w-full items-center gap-2">
                                <div className="flex items-center gap-2">
                                    {showIntegrationIcon && integrationInstanceConfiguration?.integration?.icon && (
                                        <InlineSVG
                                            className="size-6 shrink-0"
                                            src={integrationInstanceConfiguration?.integration.icon}
                                        />
                                    )}

                                    <span className="text-base font-semibold text-content-neutral-primary">
                                        {integrationInstanceConfiguration?.name}
                                    </span>
                                </div>
                            </div>
                        </div>

                        <div className="mt-1 min-h-6 sm:flex sm:items-center sm:justify-between">
                            <div className="flex items-center">
                                {integrationInstanceConfiguration.integrationInstanceConfigurationWorkflows && (
                                    <CollapsibleTrigger
                                        className="group mr-4 flex text-xs font-semibold text-muted-foreground"
                                        disabled={workflowCount === 0}
                                        ref={workflowsCollapsibleTriggerRef}
                                    >
                                        <span className="mr-1">
                                            {workflowCount === 1 ? `1 workflow` : `${workflowCount} workflows`}
                                        </span>
                                    </CollapsibleTrigger>
                                )}

                                <div onClick={(event) => event.preventDefault()} role="presentation">
                                    {showTags && integrationInstanceConfiguration.tags && (
                                        <TagList
                                            getRequest={(id, tags) => ({
                                                id: id!,
                                                updateTagsRequest: {
                                                    tags: tags || [],
                                                },
                                            })}
                                            id={integrationInstanceConfiguration.id!}
                                            readOnly={!canEditConfiguration}
                                            remainingTags={remainingTags}
                                            tags={integrationInstanceConfiguration.tags}
                                            updateTagsMutation={updateIntegrationInstanceConfigurationTagsMutation}
                                        />
                                    )}
                                </div>
                            </div>
                        </div>
                    </div>

                    <div className="flex items-center justify-end gap-x-6 [&>:last-child]:-ml-3">
                        {newerVersionAvailable && <Badge label="Newer version available" styleType="warning-filled" />}

                        <Tooltip>
                            <TooltipTrigger asChild>
                                <Badge
                                    label={`V${integrationInstanceConfiguration.integrationVersion}`}
                                    styleType="secondary-filled"
                                    weight="semibold"
                                />
                            </TooltipTrigger>

                            <TooltipContent>The integration version</TooltipContent>
                        </Tooltip>

                        <div className="flex min-w-52 flex-col items-end gap-y-1 *:flex *:min-h-6 *:items-center">
                            {enabledSwitch}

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

            {dialogs}
        </>
    );
};

export default IntegrationInstanceConfigurationListItem;
