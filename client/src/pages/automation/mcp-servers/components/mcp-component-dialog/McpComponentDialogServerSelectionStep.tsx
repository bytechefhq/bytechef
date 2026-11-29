import McpComponentSelectionGrid, {
    McpSelectableComponentI,
} from '@/pages/platform/mcp-servers/components/McpComponentSelectionGrid';
import {ComponentDefinitionBasic} from '@/shared/middleware/automation/configuration';

import useMcpComponentDialogServerSelectionStep, {
    CUSTOM_MCP_SERVER_ID,
} from './hooks/useMcpComponentDialogServerSelectionStep';

interface ServerSelectionStepProps {
    onMcpServerSelect: (mcpClientComponent: ComponentDefinitionBasic, slug: string | null, title: string) => void;
    open: boolean;
}

const McpComponentDialogServerSelectionStep = ({onMcpServerSelect, open}: ServerSelectionStepProps) => {
    const {
        handleSearchTermChange,
        handleShowMoreMcpServers,
        hiddenMcpServerCount,
        isLoading,
        mcpClientComponentDefinition,
        mcpServerItems,
        searchTerm,
    } = useMcpComponentDialogServerSelectionStep(open);

    const handleMcpServerItemSelect = (mcpServerItem: McpSelectableComponentI) => {
        if (!mcpClientComponentDefinition) {
            return;
        }

        if (mcpServerItem.id === CUSTOM_MCP_SERVER_ID) {
            onMcpServerSelect(
                mcpClientComponentDefinition,
                null,
                mcpClientComponentDefinition.title || mcpClientComponentDefinition.name
            );

            return;
        }

        onMcpServerSelect(mcpClientComponentDefinition, mcpServerItem.name, mcpServerItem.title || mcpServerItem.name);
    };

    return (
        <McpComponentSelectionGrid
            components={mcpServerItems}
            hiddenComponentCount={hiddenMcpServerCount}
            isLoading={isLoading}
            noun="MCP servers"
            onComponentSelect={handleMcpServerItemSelect}
            onSearchTermChange={handleSearchTermChange}
            onShowMore={handleShowMoreMcpServers}
            searchTerm={searchTerm}
        />
    );
};

export default McpComponentDialogServerSelectionStep;
