import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {MCP_CLIENT_COMPONENT_NAME} from '@/shared/components/mcp-server/utils/mcpServerToolComponents';
import {useGetWorkspaceConnectionsQuery} from '@/shared/queries/automation/connections.queries';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';

export const CALL_MCP_SERVER_TOOL_NAME = 'callMcpServerTool';

const showControlCharacters = (text: string) =>
    text.replace(
        /[\p{Cc}\p{Cf}\p{Zl}\p{Zp}]/gu,
        (character) => `\\u${character.codePointAt(0)!.toString(16).padStart(4, '0')}`
    );

const getHost = (url: unknown) =>
    typeof url === 'string' && URL.canParse(url) ? new URL(url).host || undefined : undefined;

interface McpServerToolApprovalTitleProps {
    connectionId: unknown;
    remoteToolName: unknown;
}

const McpServerToolApprovalTitle = ({connectionId, remoteToolName}: McpServerToolApprovalTitleProps) => {
    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);
    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const {data: connections} = useGetWorkspaceConnectionsQuery(
        {componentName: MCP_CLIENT_COMPONENT_NAME, environmentId: currentEnvironmentId, id: currentWorkspaceId!},
        currentWorkspaceId != null
    );

    const connection = connections?.find(({id}) => String(id) === String(connectionId));

    const host = getHost(connection?.connectionParameters?.url) ?? getHost(connection?.baseUri);

    return (
        <dl className="grid grid-cols-[auto_1fr] gap-x-3 gap-y-1">
            <dt className="font-medium text-muted-foreground">Server</dt>

            <dd className="min-w-0 break-words">
                <bdi>{connection ? showControlCharacters(connection.name) : 'Unknown server'}</bdi>

                <span className="font-normal text-muted-foreground">
                    {` (${host ?? `connection ${String(connectionId ?? 'unknown')}`})`}
                </span>
            </dd>

            <dt className="font-medium text-muted-foreground">Tool</dt>

            <dd className="min-w-0 break-words">
                <bdi>
                    <code>{showControlCharacters(String(remoteToolName ?? 'Unknown tool'))}</code>
                </bdi>
            </dd>
        </dl>
    );
};

export default McpServerToolApprovalTitle;
