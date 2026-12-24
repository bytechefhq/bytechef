import AiHubChatsSidebarToggle from '@/ee/pages/automation/ai-hub/AiHubChatsSidebarToggle';
import AiHubFirstPageMessage from '@/ee/pages/automation/ai-hub/AiHubFirstPageMessage';
import AiHubHomeSkeleton from '@/ee/pages/automation/ai-hub/AiHubHomeSkeleton';
import {useAiHubChatsStore} from '@/ee/pages/automation/ai-hub/chats/stores/useAiHubChatsStore';
import AiHubChatComposer from '@/ee/pages/automation/ai-hub/composer/AiHubChatComposer';
import getAiHubProviderNotice from '@/ee/pages/automation/ai-hub/getAiHubProviderNotice';
import useAiHubChatLaunchers from '@/ee/pages/automation/ai-hub/hooks/useAiHubChatLaunchers';
import useAiHubPromptFromLocation from '@/ee/pages/automation/ai-hub/hooks/useAiHubPromptFromLocation';
import AiHubSuggestionChips from '@/ee/pages/automation/ai-hub/messages/AiHubSuggestionChips';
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
import {ChevronRightIcon, MessageSquareIcon} from 'lucide-react';

const AiHubHomePanel = () => {
    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);
    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);
    const draftLlmSelection = useAiHubChatsStore((state) => state.draftLlmSelection);
    const setDraftLlmSelection = useAiHubChatsStore((state) => state.setDraftLlmSelection);
    const setDraftReasoningEffort = useAiHubChatsStore((state) => state.setDraftReasoningEffort);

    const {onSelectWorkflowChat, workflowChats} = useAiHubChatLaunchers();

    useAiHubPromptFromLocation();

    const {data: defaultModelData, isPending: isDefaultModelPending} = useAiDefaultModelQuery({
        environment: String(currentEnvironmentId),
    });
    const {data: providerCatalogData, isPending: isProviderCatalogPending} = useAiProviderCatalogQuery(
        {environment: String(currentEnvironmentId)},
        {enabled: currentEnvironmentId >= 0}
    );

    const aiProviderCatalog = providerCatalogData?.aiProviderCatalog;

    const isProviderStatePending = isProviderCatalogPending || isDefaultModelPending;

    const providerNotice = getAiHubProviderNotice({aiProviderCatalog, defaultModelData});

    const showNoProvidersEnabled = providerNotice != null;

    const shownLlmSelection =
        draftLlmSelection?.provider != null && draftLlmSelection.model != null
            ? draftLlmSelection
            : findAvailableRememberedModel(currentWorkspaceId, aiProviderCatalog);

    const shownReasoningEffort = resolveSelectedReasoningEffort(draftLlmSelection, shownLlmSelection);

    return (
        <div className="relative flex size-full flex-col">
            <div className="flex items-center justify-between p-4">
                <AiHubChatsSidebarToggle className="self-start" />
            </div>

            {!isProviderStatePending && !showNoProvidersEnabled && (
                <div className="px-4">
                    <AiHubFirstPageMessage />
                </div>
            )}

            <div className="flex flex-1 items-center justify-center px-4">
                {isProviderStatePending && <AiHubHomeSkeleton />}

                {!isProviderStatePending && providerNotice && (
                    <NoAiProvidersEmptyState description={providerNotice.description} title={providerNotice.title}>
                        {workflowChats.length > 0 && (
                            <section
                                aria-labelledby="ai-hub-workflow-chats-heading"
                                className="flex w-full max-w-xl flex-col gap-2 text-left"
                            >
                                <div>
                                    <h3
                                        className="text-sm font-medium text-content-neutral-primary"
                                        id="ai-hub-workflow-chats-heading"
                                    >
                                        Or start a workflow chat
                                    </h3>

                                    <p className="text-xs text-content-neutral-secondary">
                                        Workflow chats run your workflows, so they need no AI provider.
                                    </p>
                                </div>

                                <ul className="w-full divide-y divide-stroke-neutral-secondary overflow-hidden rounded-lg border border-stroke-neutral-secondary bg-surface-neutral-primary">
                                    {workflowChats.map((workflowChat) => (
                                        <li key={workflowChat.workflowExecutionId}>
                                            <button
                                                aria-label={workflowChat.label}
                                                className="grid w-full grid-cols-[20px_1fr_auto] items-center gap-3 px-3 py-2.5 text-left text-sm hover:bg-surface-neutral-primary-hover focus-visible:ring-2 focus-visible:ring-ring focus-visible:outline-none focus-visible:ring-inset"
                                                onClick={() =>
                                                    onSelectWorkflowChat(
                                                        workflowChat.workflowExecutionId,
                                                        workflowChat.label
                                                    )
                                                }
                                                type="button"
                                            >
                                                <MessageSquareIcon
                                                    aria-hidden="true"
                                                    className="size-4 text-content-neutral-secondary"
                                                />

                                                <span className="flex min-w-0 flex-col">
                                                    <span className="truncate font-medium text-content-neutral-primary">
                                                        {workflowChat.workflowLabel}
                                                    </span>

                                                    <span className="truncate text-xs text-content-neutral-secondary">
                                                        {workflowChat.projectName}
                                                    </span>
                                                </span>

                                                <ChevronRightIcon
                                                    aria-hidden="true"
                                                    className="size-4 text-content-neutral-secondary"
                                                />
                                            </button>
                                        </li>
                                    ))}
                                </ul>
                            </section>
                        )}
                    </NoAiProvidersEmptyState>
                )}

                {!isProviderStatePending && !showNoProvidersEnabled && (
                    <div className="flex w-full max-w-2xl flex-col gap-6">
                        <div className="text-center">
                            <h2 className="text-2xl font-semibold text-foreground">What should we get done?</h2>

                            <p className="mt-2 text-sm text-muted-foreground">
                                I'm Basil. Ask about your projects and workflows, or ask me to build a workflow.
                            </p>
                        </div>

                        <AiHubChatComposer
                            modelPicker={
                                currentWorkspaceId != null ? (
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
                                            setDraftLlmSelection(provider, model, shownReasoningEffort);
                                        }}
                                        onReasoningEffortChange={(reasoningEffort) => {
                                            writeLastUsedReasoningEffort(currentWorkspaceId, reasoningEffort);
                                            setDraftReasoningEffort(reasoningEffort);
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

                        <AiHubSuggestionChips className="mx-auto" />
                    </div>
                )}
            </div>
        </div>
    );
};

export default AiHubHomePanel;
