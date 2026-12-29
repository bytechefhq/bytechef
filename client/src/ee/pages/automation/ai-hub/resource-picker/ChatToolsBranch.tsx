import Switch from '@/components/Switch/Switch';
import {CommandGroup, CommandItem} from '@/components/ui/command';
import AiHubViewerLoading from '@/ee/pages/automation/ai-hub/AiHubViewerLoading';
import ToolComponentIcon from '@/ee/pages/automation/ai-hub/components/ToolComponentIcon';
import {useAddMcpServerAllowed} from '@/ee/pages/automation/ai-hub/hooks/useAddMcpServerAllowed';
import {useConnectedToolComponents} from '@/ee/pages/automation/ai-hub/hooks/useConnectedToolComponents';
import {useAiHubStore} from '@/ee/pages/automation/ai-hub/stores/useAiHubStore';
import {isAllMcpServersSwitch, isMcpServerDisabled} from '@/ee/pages/automation/ai-hub/utils/mcpServerSwitches';
import {MCP_CLIENT_COMPONENT_NAME} from '@/shared/components/mcp-server/utils/mcpServerToolComponents';
import {useAiHubDisabledToolsQuery, useUpdateAiHubToolEnabledMutation} from '@/shared/middleware/graphql';
import {AI_HUB_TOOLS_SETTINGS_PATH} from '@/shared/navigation/settingsPaths';
import {useQueryClient} from '@tanstack/react-query';
import {PlusIcon, SettingsIcon} from 'lucide-react';
import {useNavigate} from 'react-router-dom';

interface ChatToolsBranchProps {
    onAddMcpServer: () => void;
    onClose: () => void;
    search: string;
    workspaceId: number;
}

const ChatToolsBranch = ({onAddMcpServer, onClose, search, workspaceId}: ChatToolsBranchProps) => {
    const threadId = useAiHubStore((state) => state.chatId);

    const queryClient = useQueryClient();

    const navigate = useNavigate();

    const {connectedToolComponents, errors, loading, mcpServers} = useConnectedToolComponents();

    const addMcpServerAllowed = useAddMcpServerAllowed();

    const {
        data: disabledToolsData,
        error: disabledToolsError,
        isLoading: disabledToolsLoading,
    } = useAiHubDisabledToolsQuery({threadId, workspaceId: String(workspaceId)}, {enabled: threadId !== undefined});

    const updateToolEnabledMutation = useUpdateAiHubToolEnabledMutation({
        onSuccess: () => queryClient.invalidateQueries({queryKey: ['aiHubDisabledTools']}),
    });

    const disabledTools = disabledToolsData?.aiHubDisabledTools ?? [];

    const disabledComponents = disabledTools.filter(({toolName}) => !toolName);

    const components = connectedToolComponents.filter((component) =>
        (component.title || component.name).toLowerCase().includes(search)
    );

    const matchingMcpServers = mcpServers.filter(({title}) => title.toLowerCase().includes(search));

    const toolsLoading = loading || disabledToolsLoading;

    let message: string | undefined;

    if (disabledToolsError || errors.some((error) => error)) {
        message = 'Failed to load tools.';
    } else if (components.length === 0 && matchingMcpServers.length === 0) {
        message = search ? 'No matching tools.' : 'No connected component has tools yet.';
    }

    const allMcpServersSwitches = disabledTools.filter(isAllMcpServersSwitch);

    const allMcpServersOffInSettings = allMcpServersSwitches.some((disabledTool) => !disabledTool.threadId);

    const handleAllMcpServersEnable = () =>
        allMcpServersSwitches.forEach(({toolName}) =>
            updateToolEnabledMutation.mutate({
                componentName: MCP_CLIENT_COMPONENT_NAME,
                enabled: true,
                threadId,
                toolName: toolName ?? undefined,
                workspaceId: String(workspaceId),
            })
        );

    const handleManageTools = () => {
        onClose();

        void navigate(AI_HUB_TOOLS_SETTINGS_PATH);
    };

    return (
        <>
            <CommandGroup heading="Tools in this chat">
                {toolsLoading && <AiHubViewerLoading className="py-6" label="Loading…" />}

                {!toolsLoading && message && (
                    <div className="py-6 text-center text-sm text-muted-foreground">{message}</div>
                )}

                {!toolsLoading &&
                    !message &&
                    components.map((component) => {
                        const componentDisabled = disabledComponents.filter(
                            ({componentName}) => componentName === component.name
                        );

                        const disabledInSettings = componentDisabled.some((disabledTool) => !disabledTool.threadId);

                        const enabled = componentDisabled.length === 0;

                        return (
                            <CommandItem
                                aria-checked={enabled}
                                className="cursor-pointer"
                                disabled={disabledInSettings}
                                key={component.name}
                                onSelect={() =>
                                    updateToolEnabledMutation.mutate({
                                        componentName: component.name,
                                        enabled: !enabled,
                                        threadId,
                                        workspaceId: String(workspaceId),
                                    })
                                }
                                value={`tools-${component.name}`}
                            >
                                <ToolComponentIcon className="mr-2 size-3.5" icon={component.icon} />

                                <span className="min-w-0 flex-1 truncate">{component.title || component.name}</span>

                                {disabledInSettings && (
                                    <span className="text-xs text-muted-foreground">Off in settings</span>
                                )}

                                <Switch
                                    aria-hidden
                                    checked={enabled}
                                    className="pointer-events-none"
                                    tabIndex={-1}
                                    variant="small"
                                />
                            </CommandItem>
                        );
                    })}

                {!toolsLoading && !message && matchingMcpServers.length > 0 && allMcpServersSwitches.length > 0 && (
                    <CommandItem
                        aria-checked={false}
                        className="cursor-pointer"
                        disabled={allMcpServersOffInSettings}
                        onSelect={handleAllMcpServersEnable}
                        value="tools-all-mcp-servers"
                    >
                        <ToolComponentIcon className="mr-2 size-3.5" />

                        <span className="min-w-0 flex-1 truncate">All MCP servers</span>

                        {allMcpServersOffInSettings && (
                            <span className="text-xs text-muted-foreground">Off in settings</span>
                        )}

                        <Switch
                            aria-hidden
                            checked={false}
                            className="pointer-events-none"
                            tabIndex={-1}
                            variant="small"
                        />
                    </CommandItem>
                )}

                {!toolsLoading &&
                    !message &&
                    matchingMcpServers.map(({connectionId, icon, title}) => {
                        const disabledInSettings = isMcpServerDisabled(
                            disabledTools.filter((disabledTool) => !disabledTool.threadId),
                            connectionId
                        );

                        const enabled = !isMcpServerDisabled(disabledTools, connectionId);

                        return (
                            <CommandItem
                                aria-checked={enabled}
                                className="cursor-pointer"
                                disabled={disabledInSettings || allMcpServersSwitches.length > 0}
                                key={`mcp-server-${connectionId}`}
                                onSelect={() =>
                                    updateToolEnabledMutation.mutate({
                                        componentName: MCP_CLIENT_COMPONENT_NAME,
                                        enabled: !enabled,
                                        threadId,
                                        toolName: String(connectionId),
                                        workspaceId: String(workspaceId),
                                    })
                                }
                                value={`tools-mcp-server-${connectionId}`}
                            >
                                <ToolComponentIcon className="mr-2 size-3.5" icon={icon} />

                                <span className="min-w-0 flex-1 truncate">{title}</span>

                                <span className="text-xs text-muted-foreground">
                                    {disabledInSettings ? 'Off in settings' : 'MCP'}
                                </span>

                                <Switch
                                    aria-hidden
                                    checked={enabled}
                                    className="pointer-events-none"
                                    tabIndex={-1}
                                    variant="small"
                                />
                            </CommandItem>
                        );
                    })}
            </CommandGroup>

            <CommandGroup className="border-t">
                {addMcpServerAllowed && (
                    <CommandItem className="cursor-pointer" onSelect={onAddMcpServer} value="tools-add-mcp-server">
                        <PlusIcon className="mr-2 size-3.5" />

                        <span className="text-muted-foreground">Add MCP server</span>
                    </CommandItem>
                )}

                <CommandItem className="cursor-pointer" onSelect={handleManageTools} value="tools-manage">
                    <SettingsIcon className="mr-2 size-3.5" />

                    <span className="text-muted-foreground">Manage tools</span>
                </CommandItem>
            </CommandGroup>
        </>
    );
};

export default ChatToolsBranch;
