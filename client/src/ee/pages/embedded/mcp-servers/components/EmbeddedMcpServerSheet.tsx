import useCopilotPostTurnRegistry from '@/shared/components/copilot/stores/useCopilotPostTurnRegistry';
import {Source} from '@/shared/components/copilot/stores/useCopilotStore';
import McpServerSheet from '@/shared/components/mcp-server/McpServerSheet';
import {useQueryClient} from '@tanstack/react-query';
import {ComponentProps, useEffect} from 'react';

type EmbeddedMcpServerSheetPropsType = Omit<ComponentProps<typeof McpServerSheet>, 'copilotSource'>;

const EMBEDDED_MCP_SERVER_QUERY_KEYS = [
    'embeddedMcpComponentsByServerId',
    'embeddedMcpServers',
    'embeddedMcpToolsByComponentId',
    'mcpAutomationProjectConfigurationToolWorkflowUuids',
    'mcpAutomationProjectConfigurationsByServerId',
    'mcpIntegrationInstanceConfigurations',
    'mcpIntegrationInstanceConfigurationsByServerId',
];

const EmbeddedMcpServerSheet = (props: EmbeddedMcpServerSheetPropsType) => {
    const registerPostTurn = useCopilotPostTurnRegistry((state) => state.register);

    const queryClient = useQueryClient();

    useEffect(() => {
        return registerPostTurn(Source.MCP_SERVER_EMBEDDED, () => {
            for (const queryKey of EMBEDDED_MCP_SERVER_QUERY_KEYS) {
                void queryClient.invalidateQueries({queryKey: [queryKey]});
            }
        });
    }, [queryClient, registerPostTurn]);

    return <McpServerSheet {...props} copilotSource={Source.MCP_SERVER_EMBEDDED} />;
};

export default EmbeddedMcpServerSheet;
