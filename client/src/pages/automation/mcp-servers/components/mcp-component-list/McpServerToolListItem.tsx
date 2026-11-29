import Badge from '@/components/Badge/Badge';
import McpComponentListItemDropdownMenu from '@/pages/automation/mcp-servers/components/mcp-component-list/McpComponentListItemDropdownMenu';
import {getMcpServerToolSelection} from '@/shared/components/mcp-server/utils/mcpServerToolComponents';
import {McpComponent, McpServer} from '@/shared/middleware/graphql';
import {useGetComponentDefinitionsQuery} from '@/shared/queries/automation/componentDefinitions.queries';
import {useMemo, useState} from 'react';

import McpComponentDialog from '../mcp-component-dialog/McpComponentDialog';
import McpComponentCollapsible from './McpComponentCollapsible';

export interface McpServerToolCatalogEntryI {
    component?: string | null;
    slug: string;
    title: string;
}

interface McpServerToolListItemProps {
    connectionName?: string;
    mcpComponent: McpComponent;
    mcpServer: McpServer;
    mcpServerCatalogEntry?: McpServerToolCatalogEntryI | null;
}

const McpServerToolListItem = ({
    connectionName,
    mcpComponent,
    mcpServer,
    mcpServerCatalogEntry,
}: McpServerToolListItemProps) => {
    const [showEditDialog, setShowEditDialog] = useState(false);

    const {data: componentDefinitions} = useGetComponentDefinitionsQuery({actionDefinitions: true});

    const iconSrc = useMemo(() => {
        const iconComponentName = mcpServerCatalogEntry?.component || mcpComponent.componentName;

        const iconComponentDefinition = componentDefinitions?.find(
            (componentDefinition) => componentDefinition.name === iconComponentName
        );

        return iconComponentDefinition?.icon;
    }, [componentDefinitions, mcpComponent.componentName, mcpServerCatalogEntry?.component]);

    const title = mcpServerCatalogEntry?.title || connectionName || mcpComponent.title || mcpComponent.componentName;

    const subtitle = mcpServerCatalogEntry?.title ? connectionName : undefined;

    const toolSelection = getMcpServerToolSelection(mcpComponent.mcpTools?.[0]?.parameters);

    return (
        <McpComponentCollapsible
            badges={
                <Badge
                    className="relative z-10"
                    label={toolSelection.summary}
                    styleType="secondary-filled"
                    weight="semibold"
                />
            }
            dialog={
                <McpComponentDialog
                    mcpComponent={mcpComponent}
                    mcpServerId={mcpServer.id}
                    onOpenChange={setShowEditDialog}
                    open={showEditDialog}
                />
            }
            dropdownMenu={
                <McpComponentListItemDropdownMenu
                    mcpComponent={mcpComponent}
                    onEditClick={() => setShowEditDialog(true)}
                />
            }
            iconSrc={iconSrc}
            mcpComponent={mcpComponent}
            subtitle={subtitle}
            title={title}
        >
            {toolSelection.filterType === 'all' ? (
                <p className="text-sm text-content-neutral-secondary">Every tool of this MCP server is exposed.</p>
            ) : (
                <fieldset className="border-0 p-0">
                    <p className="mb-1 text-sm text-content-neutral-secondary">
                        {toolSelection.filterType === 'include' ? 'Included tools' : 'Excluded tools'}
                    </p>

                    <ul className="space-y-1">
                        {toolSelection.toolNames.map((toolName) => (
                            <li className="font-mono text-xs" key={toolName}>
                                {toolName}
                            </li>
                        ))}
                    </ul>
                </fieldset>
            )}
        </McpComponentCollapsible>
    );
};

export default McpServerToolListItem;
