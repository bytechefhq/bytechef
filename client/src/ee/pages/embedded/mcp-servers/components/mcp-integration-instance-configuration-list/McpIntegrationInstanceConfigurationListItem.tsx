import Badge from '@/components/Badge/Badge';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {Collapsible, CollapsibleContent} from '@/components/ui/collapsible';
import {useGetIntegrationVersionsQuery} from '@/ee/shared/queries/embedded/integrationVersions.queries';
import ListItemExpandButton from '@/shared/components/ListItemExpandButton';
import {useGetComponentDefinitionQuery} from '@/shared/queries/platform/componentDefinitions.queries';
import hasNewerPublishedVersion from '@/shared/util/hasNewerPublishedVersion';
import {ComponentIcon} from 'lucide-react';
import {useState} from 'react';
import InlineSVG from 'react-inlinesvg';

import McpIntegrationInstanceConfigurationWorkflowDialog from '../McpIntegrationInstanceConfigurationWorkflowDialog';
import McpIntegrationInstanceConfigurationListItemDropdownMenu from './McpIntegrationInstanceConfigurationListItemDropdownMenu';
import McpIntegrationInstanceConfigurationWorkflowList from './McpIntegrationInstanceConfigurationWorkflowList';
import {McpIntegrationInstanceConfigurationItemType} from './hooks/useMcpIntegrationInstanceConfigurationList';
import useMcpIntegrationInstanceConfigurationListItem from './hooks/useMcpIntegrationInstanceConfigurationListItem';

interface McpIntegrationInstanceConfigurationListItemProps {
    mcpIntegrationInstanceConfiguration: McpIntegrationInstanceConfigurationItemType;
}

const McpIntegrationInstanceConfigurationListItem = ({
    mcpIntegrationInstanceConfiguration,
}: McpIntegrationInstanceConfigurationListItemProps) => {
    const [expanded, setExpanded] = useState(false);

    const {setShowEditWorkflowsDialog, showEditWorkflowsDialog} = useMcpIntegrationInstanceConfigurationListItem();

    const {data: componentDefinition} = useGetComponentDefinitionQuery(
        {
            componentName: mcpIntegrationInstanceConfiguration.integration?.componentName || '',
            componentVersion: 1,
        },
        !!mcpIntegrationInstanceConfiguration.integration?.componentName
    );

    const {data: integrationVersions} = useGetIntegrationVersionsQuery(
        Number(mcpIntegrationInstanceConfiguration.integration?.id),
        mcpIntegrationInstanceConfiguration.integration?.id != null
    );

    const newerVersionAvailable = hasNewerPublishedVersion(
        integrationVersions,
        mcpIntegrationInstanceConfiguration.integrationVersion
    );

    return (
        <>
            <Collapsible className="group" onOpenChange={setExpanded} open={expanded}>
                <div className="relative flex items-center gap-2.5 rounded-md py-2.5 pl-3 hover:bg-surface-neutral-primary-hover">
                    <ListItemExpandButton
                        className="mr-0 after:absolute after:inset-0"
                        label={expanded ? 'Collapse integration' : 'Expand integration'}
                    />

                    {componentDefinition?.icon ? (
                        <InlineSVG className="size-6 shrink-0" src={componentDefinition.icon} />
                    ) : (
                        <ComponentIcon className="size-6 shrink-0 text-content-neutral-secondary" />
                    )}

                    <span className="min-w-0 flex-1 truncate text-sm font-medium">
                        {mcpIntegrationInstanceConfiguration.integrationInstanceConfigurationName ||
                            `Integration ${mcpIntegrationInstanceConfiguration.integrationInstanceConfigurationId}`}
                    </span>

                    {newerVersionAvailable && (
                        <Badge
                            className="relative z-10 mr-3"
                            label="Newer version available"
                            styleType="warning-filled"
                        />
                    )}

                    {mcpIntegrationInstanceConfiguration.integrationVersion && (
                        <Tooltip>
                            <TooltipTrigger asChild>
                                <Badge
                                    className="relative z-10 mr-3"
                                    label={`V${mcpIntegrationInstanceConfiguration.integrationVersion}`}
                                    styleType="secondary-filled"
                                    weight="semibold"
                                />
                            </TooltipTrigger>

                            <TooltipContent>Integration Version</TooltipContent>
                        </Tooltip>
                    )}

                    <Tooltip>
                        <TooltipTrigger className="relative z-10 flex shrink-0 items-center justify-end text-xs whitespace-nowrap text-content-neutral-secondary tabular-nums">
                            {mcpIntegrationInstanceConfiguration.lastModifiedDate
                                ? new Date(mcpIntegrationInstanceConfiguration.lastModifiedDate).toLocaleDateString()
                                : '-'}
                        </TooltipTrigger>

                        <TooltipContent>
                            {mcpIntegrationInstanceConfiguration.lastModifiedDate
                                ? `Modified at ${new Date(mcpIntegrationInstanceConfiguration.lastModifiedDate).toLocaleDateString()} ${new Date(mcpIntegrationInstanceConfiguration.lastModifiedDate).toLocaleTimeString()}`
                                : 'Modified Date'}
                        </TooltipContent>
                    </Tooltip>

                    <McpIntegrationInstanceConfigurationListItemDropdownMenu
                        mcpIntegrationInstanceConfiguration={mcpIntegrationInstanceConfiguration}
                        onEditWorkflowsClick={() => setShowEditWorkflowsDialog(true)}
                    />
                </div>

                <CollapsibleContent>
                    <div className="px-3 py-2 pl-10">
                        <McpIntegrationInstanceConfigurationWorkflowList
                            componentName={mcpIntegrationInstanceConfiguration.integration?.componentName || ''}
                            integrationInstanceConfigurationName={
                                mcpIntegrationInstanceConfiguration.integrationInstanceConfigurationName ?? undefined
                            }
                            integrationVersion={mcpIntegrationInstanceConfiguration.integrationVersion ?? undefined}
                            mcpIntegrationInstanceConfigurationWorkflows={
                                mcpIntegrationInstanceConfiguration.mcpIntegrationInstanceConfigurationWorkflows
                            }
                        />
                    </div>
                </CollapsibleContent>
            </Collapsible>

            {showEditWorkflowsDialog && (
                <McpIntegrationInstanceConfigurationWorkflowDialog
                    mcpIntegrationInstanceConfiguration={mcpIntegrationInstanceConfiguration}
                    onClose={() => setShowEditWorkflowsDialog(false)}
                />
            )}
        </>
    );
};

export default McpIntegrationInstanceConfigurationListItem;
