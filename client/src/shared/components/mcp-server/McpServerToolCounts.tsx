import {McpServer} from '@/shared/middleware/graphql';

interface McpServerToolCountsProps {
    mcpServer: McpServer;
    workflowToolCount: number;
}

const McpServerToolCounts = ({mcpServer, workflowToolCount}: McpServerToolCountsProps) => {
    const componentToolCount = (mcpServer.mcpComponents ?? []).reduce(
        (count, mcpComponent) => count + (mcpComponent?.mcpTools?.length ?? 0),
        0
    );

    const toolCount = componentToolCount + workflowToolCount;

    return <span className="mr-1">{toolCount === 1 ? '1 tool' : `${toolCount} tools`}</span>;
};

export default McpServerToolCounts;
