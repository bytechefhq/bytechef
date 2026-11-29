import McpComponentListItem from '@/pages/automation/mcp-servers/components/mcp-component-list/McpComponentListItem';
import useMcpComponentList from '@/pages/automation/mcp-servers/components/mcp-component-list/hooks/useMcpComponentList';
import McpToolListSkeleton from '@/pages/platform/mcp-servers/components/McpToolListSkeleton';
import {isMcpServerToolComponent} from '@/shared/components/mcp-server/utils/mcpServerToolComponents';
import {McpComponentsByServerIdQuery, McpServer} from '@/shared/middleware/graphql';
import {useMemo} from 'react';

import McpServerToolListItem from './McpServerToolListItem';
import useMcpServerToolConnectionNames from './hooks/useMcpServerToolConnectionNames';

type McpComponentItemType = NonNullable<NonNullable<McpComponentsByServerIdQuery['mcpComponentsByServerId']>[number]>;

interface McpComponentListProps {
    mcpServer: McpServer;
    mcpServerToolsTabEnabled?: boolean;
    variant?: 'components' | 'servers';
}

const McpComponentList = ({
    mcpServer,
    mcpServerToolsTabEnabled = false,
    variant = 'components',
}: McpComponentListProps) => {
    const {data, isMcpComponentsLoading} = useMcpComponentList(mcpServer.id!);

    const serversVariant = variant === 'servers';

    const connectionNamesById = useMcpServerToolConnectionNames(serversVariant);

    const sortedComponents = useMemo(() => {
        const mcpComponents = (data?.mcpComponentsByServerId ?? []).filter(
            (mcpComponent): mcpComponent is McpComponentItemType => mcpComponent != null
        );

        const visibleComponents = mcpComponents.filter((mcpComponent) => {
            if (serversVariant) {
                return isMcpServerToolComponent(mcpComponent);
            }

            return !mcpServerToolsTabEnabled || !isMcpServerToolComponent(mcpComponent);
        });

        return visibleComponents.sort((mcpComponent, otherMcpComponent) =>
            mcpComponent.componentName.localeCompare(otherMcpComponent.componentName)
        );
    }, [data?.mcpComponentsByServerId, mcpServerToolsTabEnabled, serversVariant]);

    if (isMcpComponentsLoading) {
        return <McpToolListSkeleton />;
    }

    if (!sortedComponents.length) {
        return <></>;
    }

    return (
        <div className="divide-y divide-stroke-neutral-primary">
            {sortedComponents.map(({mcpServerCatalogEntry, ...mcpComponent}) =>
                serversVariant ? (
                    <McpServerToolListItem
                        connectionName={
                            mcpComponent.connectionId ? connectionNamesById.get(mcpComponent.connectionId) : undefined
                        }
                        key={mcpComponent.id}
                        mcpComponent={mcpComponent}
                        mcpServer={mcpServer}
                        mcpServerCatalogEntry={mcpServerCatalogEntry}
                    />
                ) : (
                    <McpComponentListItem key={mcpComponent.id} mcpComponent={mcpComponent} mcpServer={mcpServer} />
                )
            )}
        </div>
    );
};

export default McpComponentList;
