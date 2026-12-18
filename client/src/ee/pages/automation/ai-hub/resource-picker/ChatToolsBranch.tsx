import Switch from '@/components/Switch/Switch';
import {CommandGroup, CommandItem} from '@/components/ui/command';
import AiHubViewerLoading from '@/ee/pages/automation/ai-hub/AiHubViewerLoading';
import ToolComponentIcon from '@/ee/pages/automation/ai-hub/components/ToolComponentIcon';
import {useConnectedToolComponents} from '@/ee/pages/automation/ai-hub/hooks/useConnectedToolComponents';
import {useAiHubStore} from '@/ee/pages/automation/ai-hub/stores/useAiHubStore';
import {useAiHubDisabledToolsQuery, useUpdateAiHubToolEnabledMutation} from '@/shared/middleware/graphql';
import {AI_HUB_TOOLS_SETTINGS_PATH} from '@/shared/navigation/settingsPaths';
import {useQueryClient} from '@tanstack/react-query';
import {SettingsIcon} from 'lucide-react';
import {useNavigate} from 'react-router-dom';

interface ChatToolsBranchProps {
    onClose: () => void;
    search: string;
    workspaceId: number;
}

const ChatToolsBranch = ({onClose, search, workspaceId}: ChatToolsBranchProps) => {
    const threadId = useAiHubStore((state) => state.chatId);

    const queryClient = useQueryClient();

    const navigate = useNavigate();

    const {connectedToolComponents, errors, loading} = useConnectedToolComponents();

    const {
        data: disabledToolsData,
        error: disabledToolsError,
        isLoading: disabledToolsLoading,
    } = useAiHubDisabledToolsQuery({threadId, workspaceId: String(workspaceId)}, {enabled: threadId !== undefined});

    const updateToolEnabledMutation = useUpdateAiHubToolEnabledMutation({
        onSuccess: () => queryClient.invalidateQueries({queryKey: ['aiHubDisabledTools']}),
    });

    const disabledComponents = (disabledToolsData?.aiHubDisabledTools ?? []).filter(({toolName}) => !toolName);

    const components = connectedToolComponents.filter((component) =>
        (component.title || component.name).toLowerCase().includes(search)
    );

    const toolsLoading = loading || disabledToolsLoading;

    let message: string | undefined;

    if (disabledToolsError || errors.some((error) => error)) {
        message = 'Failed to load tools.';
    } else if (components.length === 0) {
        message = search ? 'No matching tools.' : 'No connected component has tools yet.';
    }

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
            </CommandGroup>

            <CommandGroup className="border-t">
                <CommandItem className="cursor-pointer" onSelect={handleManageTools} value="tools-manage">
                    <SettingsIcon className="mr-2 size-3.5" />

                    <span className="text-muted-foreground">Manage tools</span>
                </CommandItem>
            </CommandGroup>
        </>
    );
};

export default ChatToolsBranch;
