import Button from '@/components/Button/Button';
import EmptyState from '@/components/EmptyState/EmptyState';
import PageLoader from '@/components/PageLoader';
import Switch from '@/components/Switch/Switch';
import AddMcpServerDialog from '@/ee/pages/automation/ai-hub/components/AddMcpServerDialog';
import ToolComponentIcon from '@/ee/pages/automation/ai-hub/components/ToolComponentIcon';
import {useAddMcpServerAllowed} from '@/ee/pages/automation/ai-hub/hooks/useAddMcpServerAllowed';
import {useConnectedToolComponents} from '@/ee/pages/automation/ai-hub/hooks/useConnectedToolComponents';
import ToolComponentItem from '@/ee/pages/automation/ai-hub/settings/components/ToolComponentItem';
import {isAllMcpServersSwitch, isMcpServerDisabled} from '@/ee/pages/automation/ai-hub/utils/mcpServerSwitches';
import ComponentsTabToolbar from '@/ee/pages/settings/platform/components/components/ComponentsTabToolbar';
import LazyConnectionDialog from '@/pages/automation/connections2/components/LazyConnectionDialog';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {MCP_CLIENT_COMPONENT_NAME} from '@/shared/components/mcp-server/utils/mcpServerToolComponents';
import {type Connection} from '@/shared/middleware/automation/configuration';
import {useAiHubDisabledToolsQuery, useUpdateAiHubToolEnabledMutation} from '@/shared/middleware/graphql';
import {useCreateConnectionMutation} from '@/shared/mutations/automation/connections.mutations';
import {ConnectionKeys, useGetConnectionTagsQuery} from '@/shared/queries/automation/connections.queries';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {useQueryClient} from '@tanstack/react-query';
import {PlusIcon, WrenchIcon} from 'lucide-react';
import {useState} from 'react';

const Tools = () => {
    const [addMcpServerOpen, setAddMcpServerOpen] = useState(false);
    const [connectionDialogOpen, setConnectionDialogOpen] = useState(false);

    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);
    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const queryClient = useQueryClient();

    const {connectedToolComponents, errors, loading, mcpServers, toolComponents} = useConnectedToolComponents();

    const addMcpServerAllowed = useAddMcpServerAllowed();

    const workspaceId = String(currentWorkspaceId ?? '');

    const {
        data: disabledToolsData,
        error: disabledToolsError,
        isLoading: disabledToolsLoading,
    } = useAiHubDisabledToolsQuery({workspaceId}, {enabled: currentWorkspaceId != null});

    const updateToolEnabledMutation = useUpdateAiHubToolEnabledMutation({
        onSuccess: () => queryClient.invalidateQueries({queryKey: ['aiHubDisabledTools']}),
    });

    const disabledTools = disabledToolsData?.aiHubDisabledTools ?? [];

    const toolsConnected = connectedToolComponents.length > 0 || mcpServers.length > 0;

    const addMcpServerButton = addMcpServerAllowed && (
        <Button label="Add MCP server" onClick={() => setAddMcpServerOpen(true)} variant="outline" />
    );

    const allMcpServersSwitches = disabledTools.filter(isAllMcpServersSwitch);

    const handleAllMcpServersEnable = () =>
        allMcpServersSwitches.forEach(({toolName}) =>
            updateToolEnabledMutation.mutate({
                componentName: MCP_CLIENT_COMPONENT_NAME,
                enabled: true,
                toolName: toolName ?? undefined,
                workspaceId,
            })
        );

    return (
        <>
            {toolsConnected && (
                <ComponentsTabToolbar>
                    {addMcpServerButton}

                    <Button icon={<PlusIcon />} label="Add connection" onClick={() => setConnectionDialogOpen(true)} />
                </ComponentsTabToolbar>
            )}

            <PageLoader errors={[...errors, disabledToolsError]} loading={loading || disabledToolsLoading}>
                {toolsConnected ? (
                    <ul className="divide-y rounded-md border">
                        {connectedToolComponents.map((component) => {
                            const componentDisabledTools = disabledTools.filter(
                                (disabledTool) => disabledTool.componentName === component.name
                            );

                            return (
                                <ToolComponentItem
                                    component={component}
                                    disabledToolNames={componentDisabledTools.flatMap(({toolName}) => toolName ?? [])}
                                    enabled={!componentDisabledTools.some(({toolName}) => !toolName)}
                                    key={component.name}
                                    onEnabledChange={(enabled, toolName) =>
                                        updateToolEnabledMutation.mutate({
                                            componentName: component.name,
                                            enabled,
                                            toolName,
                                            workspaceId,
                                        })
                                    }
                                />
                            );
                        })}

                        {mcpServers.length > 0 && allMcpServersSwitches.length > 0 && (
                            <li className="flex items-center gap-3 px-4 py-3">
                                <span aria-hidden className="size-4 shrink-0" />

                                <ToolComponentIcon className="size-5" />

                                <span className="flex-1 truncate text-sm font-medium">All MCP servers</span>

                                <Switch
                                    aria-label="Use all MCP servers"
                                    checked={false}
                                    onCheckedChange={handleAllMcpServersEnable}
                                />
                            </li>
                        )}

                        {mcpServers.map(({connectionId, icon, title}) => (
                            <li className="flex items-center gap-3 px-4 py-3" key={`mcp-server-${connectionId}`}>
                                <span aria-hidden className="size-4 shrink-0" />

                                <ToolComponentIcon className="size-5" icon={icon} />

                                <span className="truncate text-sm font-medium">{title}</span>

                                <span className="flex-1 text-xs text-content-neutral-secondary">MCP server</span>

                                <Switch
                                    aria-label={`Use ${title}`}
                                    checked={!isMcpServerDisabled(disabledTools, connectionId)}
                                    disabled={allMcpServersSwitches.length > 0}
                                    onCheckedChange={(checked) =>
                                        updateToolEnabledMutation.mutate({
                                            componentName: MCP_CLIENT_COMPONENT_NAME,
                                            enabled: checked,
                                            toolName: String(connectionId),
                                            workspaceId,
                                        })
                                    }
                                />
                            </li>
                        ))}
                    </ul>
                ) : (
                    <EmptyState
                        actions={
                            <>
                                <Button label="Add connection" onClick={() => setConnectionDialogOpen(true)} />

                                {addMcpServerButton}
                            </>
                        }
                        description="Connect a component or an MCP server, and the assistant can use its tools in your chats."
                        icon={<WrenchIcon />}
                        title="No tools yet"
                    />
                )}
            </PageLoader>

            {addMcpServerOpen && <AddMcpServerDialog onClose={() => setAddMcpServerOpen(false)} />}

            {connectionDialogOpen && (
                <LazyConnectionDialog
                    componentDefinitions={toolComponents}
                    connection={{environmentId: currentEnvironmentId} as Connection}
                    connectionTagsQueryKey={ConnectionKeys.connectionTags}
                    connectionsQueryKey={ConnectionKeys.connections}
                    onClose={() => setConnectionDialogOpen(false)}
                    useCreateConnectionMutation={useCreateConnectionMutation}
                    useGetConnectionTagsQuery={useGetConnectionTagsQuery}
                />
            )}
        </>
    );
};

export default Tools;
