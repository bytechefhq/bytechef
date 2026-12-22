import McpToolPermissionsField from '@/shared/components/mcp-server/McpToolPermissionsField';
import {useAiAgentMcpClientToolsQuery} from '@/shared/middleware/graphql';

interface AgentMcpToolPermissionsProps {
    agentId: string;
    connectionId?: number;
    gated?: boolean;
    isNew?: boolean;
    onChange: (parameters: Record<string, unknown>) => void;
    parameters: Record<string, unknown>;
}

const AgentMcpToolPermissions = ({
    agentId,
    connectionId,
    gated,
    isNew,
    onChange,
    parameters,
}: AgentMcpToolPermissionsProps) => {
    const {data, error, isLoading} = useAiAgentMcpClientToolsQuery(
        {agentId, connectionId: String(connectionId)},
        {enabled: connectionId != null, retry: false}
    );

    return (
        <McpToolPermissionsField
            askAvailable
            connectionId={connectionId}
            gated={gated}
            isNew={isNew}
            onChange={onChange}
            parameters={parameters}
            query={{data: data?.aiAgentMcpClientTools, error, isLoading}}
        />
    );
};

export default AgentMcpToolPermissions;
