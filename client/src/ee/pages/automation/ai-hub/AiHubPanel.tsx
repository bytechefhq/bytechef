import Button from '@/components/Button/Button';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import AiHubChatsSidebarToggle from '@/ee/pages/automation/ai-hub/AiHubChatsSidebarToggle';
import AiHubComposerSkeleton from '@/ee/pages/automation/ai-hub/AiHubComposerSkeleton';
import AiHubViewOnlyNotice from '@/ee/pages/automation/ai-hub/AiHubViewOnlyNotice';
import AiHubArtifactsCard from '@/ee/pages/automation/ai-hub/artifacts/AiHubArtifactsCard';
import useAiHubArtifactsCard from '@/ee/pages/automation/ai-hub/artifacts/useAiHubArtifactsCard';
import AiHubChatPresence from '@/ee/pages/automation/ai-hub/chats/AiHubChatPresence';
import {getChatDisplayTitle, isWebhookBridgedChat} from '@/ee/pages/automation/ai-hub/chats/aiHubChat';
import {useAiHubChatAccess} from '@/ee/pages/automation/ai-hub/chats/aiHubChatAccess';
import useCurrentAiHubChat from '@/ee/pages/automation/ai-hub/chats/hooks/useCurrentAiHubChat';
import {useAiHubChatsStore} from '@/ee/pages/automation/ai-hub/chats/stores/useAiHubChatsStore';
import AiHubChatComposer from '@/ee/pages/automation/ai-hub/composer/AiHubChatComposer';
import getAiHubProviderNotice from '@/ee/pages/automation/ai-hub/getAiHubProviderNotice';
import useAiHubChatLaunchers from '@/ee/pages/automation/ai-hub/hooks/useAiHubChatLaunchers';
import AiHubThread from '@/ee/pages/automation/ai-hub/messages/AiHubThread';
import useAiHubSettingsStore from '@/ee/pages/automation/ai-hub/stores/useAiHubSettingsStore';
import {useAiHubTabsStore} from '@/ee/pages/automation/ai-hub/stores/useAiHubTabsStore';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import NoAiProvidersEmptyState from '@/shared/components/ai/NoAiProvidersEmptyState';
import ModelPicker from '@/shared/components/ai/model-picker/ModelPicker';
import {writeLastUsedModel, writeLastUsedReasoningEffort} from '@/shared/components/ai/model-picker/lastUsedModel';
import {
    findAvailableRememberedModel,
    resolveSelectedReasoningEffort,
} from '@/shared/components/ai/model-picker/resolveRememberedModel';
import {useAiDefaultModelQuery, useAiProviderCatalogQuery} from '@/shared/middleware/graphql';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {ListIcon, PanelRightIcon} from 'lucide-react';
import {twMerge} from 'tailwind-merge';
import {useShallow} from 'zustand/react/shallow';

const AiHubPanel = () => {
    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);
    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);
    const currentChatId = useAiHubChatsStore((state) => state.currentChatId);
    const chatLlmSelection = useAiHubChatsStore((state) =>
        currentChatId != null ? state.chatLlmSelections[currentChatId] : undefined
    );
    const setChatLlmSelection = useAiHubChatsStore((state) => state.setChatLlmSelection);
    const setChatReasoningEffort = useAiHubChatsStore((state) => state.setChatReasoningEffort);
    const setArtifactsCardHidden = useAiHubSettingsStore((state) => state.setArtifactsCardHidden);

    const {rightPanelOpen, setRightPanelOpen} = useAiHubTabsStore(
        useShallow((state) => ({
            rightPanelOpen: state.rightPanelOpen,
            setRightPanelOpen: state.setRightPanelOpen,
        }))
    );

    const {data: defaultModelData, isPending: isDefaultModelPending} = useAiDefaultModelQuery({
        environment: String(currentEnvironmentId),
    });
    const {data: providerCatalogData, isPending: isProviderCatalogPending} = useAiProviderCatalogQuery(
        {environment: String(currentEnvironmentId)},
        {enabled: currentEnvironmentId >= 0}
    );

    const {canParticipate, owner} = useAiHubChatAccess();
    const currentChat = useCurrentAiHubChat();

    const {onSelectWorkflowChat, workflowChats} = useAiHubChatLaunchers();

    const {available: artifactsAvailable, visible: artifactsCardVisible} = useAiHubArtifactsCard();

    const chatTitle = currentChat ? getChatDisplayTitle(currentChat) : 'New Chat';

    const isWorkflowChat = isWebhookBridgedChat(currentChat?.kind);

    const aiProviderCatalog = providerCatalogData?.aiProviderCatalog;

    const showProviderCatalogLoader =
        canParticipate && !isWorkflowChat && (isProviderCatalogPending || isDefaultModelPending);

    const providerNotice =
        isWorkflowChat || !canParticipate
            ? undefined
            : getAiHubProviderNotice({aiProviderCatalog, continuingChat: true, defaultModelData});

    const showNoProvidersEnabled = providerNotice != null;

    const shownLlmSelection =
        chatLlmSelection?.provider != null && chatLlmSelection.model != null
            ? chatLlmSelection
            : findAvailableRememberedModel(currentWorkspaceId, aiProviderCatalog);

    const shownReasoningEffort = resolveSelectedReasoningEffort(chatLlmSelection, shownLlmSelection);

    return (
        <div className="relative flex size-full min-h-[50vh] flex-col overflow-x-hidden">
            <AiHubArtifactsCard />

            <div className="flex items-center justify-between gap-4 p-4">
                <div className="flex min-w-0 flex-1 items-center gap-2 self-start">
                    <AiHubChatsSidebarToggle />

                    <h2 className="min-w-0 truncate text-base font-medium" title={chatTitle}>
                        {chatTitle}
                    </h2>

                    {isWorkflowChat && (
                        <span
                            className="shrink-0 rounded-full bg-surface-brand-secondary px-2 py-1 text-xs leading-none font-medium text-content-brand-primary"
                            title="This chat runs a workflow. Messages go to the workflow's chat trigger instead of an LLM."
                        >
                            Workflow chat
                        </span>
                    )}
                </div>

                <div className="flex min-w-0 items-center gap-1">
                    <AiHubChatPresence />

                    {artifactsAvailable && (
                        <Tooltip>
                            <TooltipTrigger asChild>
                                <Button
                                    aria-label={artifactsCardVisible ? 'Hide artifacts' : 'Show artifacts'}
                                    aria-pressed={artifactsCardVisible}
                                    className={twMerge(artifactsCardVisible && 'bg-accent')}
                                    icon={<ListIcon />}
                                    onClick={() => setArtifactsCardHidden(artifactsCardVisible)}
                                    size="icon"
                                    variant="ghost"
                                />
                            </TooltipTrigger>

                            <TooltipContent>
                                {artifactsCardVisible ? 'Hide artifacts' : 'Show artifacts'}
                            </TooltipContent>
                        </Tooltip>
                    )}

                    {!rightPanelOpen && (
                        <Tooltip>
                            <TooltipTrigger asChild>
                                <Button
                                    aria-label="Open resource panel"
                                    icon={<PanelRightIcon />}
                                    onClick={() => setRightPanelOpen(true)}
                                    size="icon"
                                    variant="ghost"
                                />
                            </TooltipTrigger>

                            <TooltipContent>Show resources</TooltipContent>
                        </Tooltip>
                    )}
                </div>
            </div>

            <div className="relative -mr-1 flex min-h-0 flex-1 flex-col">
                <div className="min-h-0 flex-1">
                    <AiHubThread
                        contentInsetRight={artifactsCardVisible}
                        showSuggestions={
                            canParticipate && !isWorkflowChat && !showProviderCatalogLoader && !showNoProvidersEnabled
                        }
                    />
                </div>

                <div
                    className={twMerge(
                        'transition-[padding] duration-200 ease-in-out',
                        artifactsCardVisible && 'pr-68'
                    )}
                >
                    {!canParticipate && <AiHubViewOnlyNotice owner={owner} />}

                    {showProviderCatalogLoader && <AiHubComposerSkeleton />}

                    {providerNotice && (
                        <div className="flex justify-center px-4 py-6">
                            <NoAiProvidersEmptyState
                                description={providerNotice.description}
                                title={providerNotice.title}
                            />
                        </div>
                    )}

                    {canParticipate && !showProviderCatalogLoader && !showNoProvidersEnabled && (
                        <AiHubChatComposer
                            modelPicker={
                                !isWorkflowChat && currentChatId != null && currentWorkspaceId != null ? (
                                    <ModelPicker
                                        defaultModel={defaultModelData?.aiDefaultModel?.model ?? null}
                                        defaultProvider={defaultModelData?.aiDefaultModel?.provider ?? null}
                                        environment={currentEnvironmentId}
                                        onChange={(provider, model) => {
                                            writeLastUsedModel(
                                                currentWorkspaceId,
                                                provider,
                                                model,
                                                shownReasoningEffort
                                            );
                                            setChatLlmSelection(currentChatId, provider, model, shownReasoningEffort);
                                        }}
                                        onReasoningEffortChange={(reasoningEffort) => {
                                            writeLastUsedReasoningEffort(currentWorkspaceId, reasoningEffort);
                                            setChatReasoningEffort(currentChatId, reasoningEffort);
                                        }}
                                        onSelectWorkflowChat={onSelectWorkflowChat}
                                        selectedModel={shownLlmSelection?.model ?? null}
                                        selectedProvider={shownLlmSelection?.provider ?? null}
                                        selectedReasoningEffort={shownReasoningEffort}
                                        workflowChats={workflowChats}
                                    />
                                ) : null
                            }
                        />
                    )}
                </div>
            </div>
        </div>
    );
};

export default AiHubPanel;
