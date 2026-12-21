import {McpSelectableComponentI} from '@/pages/platform/mcp-servers/components/McpComponentSelectionGrid';
import useMcpServerCatalogTab from '@/shared/components/mcp-server/hooks/useMcpServerCatalogTab';
import {MCP_CLIENT_COMPONENT_NAME} from '@/shared/components/mcp-server/utils/mcpServerToolComponents';
import {useGetComponentDefinitionsQuery} from '@/shared/queries/automation/componentDefinitions.queries';
import {useMemo, useState} from 'react';

export const CUSTOM_MCP_SERVER_ID = 'custom-mcp-server';

export const MCP_SERVER_PAGE_SIZE = 30;

const useMcpComponentDialogServerSelectionStep = (open: boolean) => {
    const [searchTerm, setSearchTerm] = useState('');
    const [visibleMcpServerCount, setVisibleMcpServerCount] = useState(MCP_SERVER_PAGE_SIZE);

    const {catalogEntries} = useMcpServerCatalogTab();

    const {data: componentDefinitions = [], isLoading: isLoadingComponentDefinitions} = useGetComponentDefinitionsQuery(
        {actionDefinitions: true},
        open
    );

    const mcpClientComponentDefinition = useMemo(
        () =>
            componentDefinitions.find((componentDefinition) => componentDefinition.name === MCP_CLIENT_COMPONENT_NAME),
        [componentDefinitions]
    );

    const matchingCatalogItems = useMemo<McpSelectableComponentI[]>(() => {
        const iconsByComponentName = new Map(
            componentDefinitions.map((componentDefinition) => [componentDefinition.name, componentDefinition.icon])
        );

        const catalogItems = catalogEntries.map((catalogEntry) => ({
            description: catalogEntry.description,
            icon: (catalogEntry.component && iconsByComponentName.get(catalogEntry.component)) || undefined,
            id: catalogEntry.slug,
            name: catalogEntry.slug,
            title: catalogEntry.title,
            version: null,
        }));

        const searchLower = searchTerm.toLowerCase();

        return catalogItems.filter(
            (catalogItem) =>
                catalogItem.title.toLowerCase().includes(searchLower) ||
                catalogItem.name.toLowerCase().includes(searchLower) ||
                (catalogItem.description || '').toLowerCase().includes(searchLower)
        );
    }, [catalogEntries, componentDefinitions, searchTerm]);

    const hiddenMcpServerCount = Math.max(matchingCatalogItems.length - visibleMcpServerCount, 0);

    const mcpServerItems = useMemo<McpSelectableComponentI[]>(
        () => [
            ...matchingCatalogItems.slice(0, visibleMcpServerCount),
            {
                description: 'Connect to any other MCP server by its URL.',
                icon: mcpClientComponentDefinition?.icon,
                id: CUSTOM_MCP_SERVER_ID,
                name: CUSTOM_MCP_SERVER_ID,
                title: 'Custom MCP server',
                version: null,
            },
        ],
        [matchingCatalogItems, mcpClientComponentDefinition?.icon, visibleMcpServerCount]
    );

    const handleSearchTermChange = (newSearchTerm: string) => {
        setSearchTerm(newSearchTerm);
        setVisibleMcpServerCount(MCP_SERVER_PAGE_SIZE);
    };

    const handleShowMoreMcpServers = () =>
        setVisibleMcpServerCount((currentVisibleMcpServerCount) => currentVisibleMcpServerCount + MCP_SERVER_PAGE_SIZE);

    return {
        handleSearchTermChange,
        handleShowMoreMcpServers,
        hiddenMcpServerCount,
        isLoading: isLoadingComponentDefinitions,
        mcpClientComponentDefinition,
        mcpServerItems,
        searchTerm,
    };
};

export default useMcpComponentDialogServerSelectionStep;
