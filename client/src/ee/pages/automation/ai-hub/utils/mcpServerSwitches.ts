import {
    MCP_CLIENT_COMPONENT_NAME,
    MCP_CLIENT_TOOLS_NAME,
} from '@/shared/components/mcp-server/utils/mcpServerToolComponents';

interface DisabledToolI {
    componentName: string;
    toolName?: string | null;
}

export const isAllMcpServersSwitch = ({componentName, toolName}: DisabledToolI) =>
    componentName === MCP_CLIENT_COMPONENT_NAME && (!toolName || toolName === MCP_CLIENT_TOOLS_NAME);

export const isMcpServerDisabled = (disabledTools: DisabledToolI[], connectionId: number) =>
    disabledTools.some(
        (disabledTool) =>
            isAllMcpServersSwitch(disabledTool) ||
            (disabledTool.componentName === MCP_CLIENT_COMPONENT_NAME && disabledTool.toolName === String(connectionId))
    );
