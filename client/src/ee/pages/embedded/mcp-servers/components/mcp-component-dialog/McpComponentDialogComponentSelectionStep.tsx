import {EmbeddedMcpComponentType} from '@/ee/pages/embedded/mcp-servers/embeddedMcpComponent.types';
import McpComponentSelectionGrid from '@/pages/platform/mcp-servers/components/McpComponentSelectionGrid';

import {McpIntegrationComponentOptionI} from './hooks/useMcpComponentDialog';
import useMcpComponentDialogComponentSelectionStep from './hooks/useMcpComponentDialogComponentSelectionStep';

interface ComponentSelectionStepProps {
    mcpComponent?: EmbeddedMcpComponentType;
    mcpServerId: string;
    open: boolean;
    onComponentSelect: (component: McpIntegrationComponentOptionI) => void;
}

const McpComponentDialogComponentSelectionStep = ({
    mcpComponent,
    mcpServerId,
    onComponentSelect,
    open,
}: ComponentSelectionStepProps) => {
    const {filteredComponents, isComponentAdded, isLoadingComponents, searchTerm, setSearchTerm} =
        useMcpComponentDialogComponentSelectionStep(open, mcpServerId, mcpComponent);

    return (
        <McpComponentSelectionGrid
            components={filteredComponents}
            isComponentAdded={isComponentAdded}
            isLoading={isLoadingComponents}
            onComponentSelect={onComponentSelect}
            onSearchTermChange={setSearchTerm}
            searchTerm={searchTerm}
        />
    );
};

export default McpComponentDialogComponentSelectionStep;
