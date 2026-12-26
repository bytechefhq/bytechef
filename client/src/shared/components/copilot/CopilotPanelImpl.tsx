import Button from '@/components/Button/Button';
import LoadingDots from '@/components/LoadingDots';
import {Tooltip, TooltipContent, TooltipTrigger} from '@/components/Tooltip/Tooltip';
import {Thread} from '@/components/assistant-ui/thread';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import BetaBadge from '@/shared/components/BetaBadge';
import ModeSwitch from '@/shared/components/ModeSwitch/ModeSwitch';
import AiChatFeedbackButtons from '@/shared/components/ai-chat/messages/AiChatFeedbackButtons';
import {aiChatDataComponents} from '@/shared/components/ai-chat/messages/aiChatDataComponents';
import NoAiProvidersEmptyState from '@/shared/components/ai/NoAiProvidersEmptyState';
import ModelPicker from '@/shared/components/ai/model-picker/ModelPicker';
import {writeLastUsedModel, writeLastUsedReasoningEffort} from '@/shared/components/ai/model-picker/lastUsedModel';
import {findAvailableRememberedModel} from '@/shared/components/ai/model-picker/resolveRememberedModel';
import CopilotPanelBoundary from '@/shared/components/copilot/CopilotPanelBoundary';
import {CopilotSuggestionType, getCopilotSuggestions} from '@/shared/components/copilot/copilotSuggestions';
import {CopilotRuntimeProvider} from '@/shared/components/copilot/runtime-providers/CopilotRuntimeProvider';
import useCopilotPanelStore from '@/shared/components/copilot/stores/useCopilotPanelStore';
import {
    MODE,
    Source,
    hasCopilotTools,
    isConnectedUserSource,
    isWorkflowEditorSource,
    useCopilotStore,
} from '@/shared/components/copilot/stores/useCopilotStore';
import {useAiDefaultModelQuery, useAiProviderCatalogQuery} from '@/shared/middleware/graphql';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {MessageSquareXIcon, XIcon} from 'lucide-react';
import {useCallback, useEffect, useRef, useState} from 'react';
import {useLocation} from 'react-router-dom';
import {twMerge} from 'tailwind-merge';
import {useShallow} from 'zustand/react/shallow';

const ANIMATION_DURATION_MS = 300;

interface CopilotPanelProps {
    className?: string;
    headerClassName?: string;
    onClose?: () => void;
    open: boolean;
    source?: Source;
}

interface CopilotPanelContentProps extends Omit<CopilotPanelProps, 'open'> {
    hideHeader?: boolean;
    suggestions?: CopilotSuggestionType[];
    transparent?: boolean;
}

export const CopilotPanelContent = ({
    className,
    headerClassName,
    hideHeader = false,
    onClose,
    source,
    suggestions: suggestionsOverride,
    transparent = false,
}: CopilotPanelContentProps) => {
    const {
        composerPlaceholder,
        context,
        generateConversationId,
        hasMessages,
        resetMessages,
        selectedLlmModel,
        selectedLlmProvider,
        selectedReasoningEffort,
        setComposerPlaceholder,
        setContext,
        setSelectedLlm,
        setSelectedReasoningEffort,
    } = useCopilotStore(
        useShallow((state) => ({
            composerPlaceholder: state.composerPlaceholder,
            context: state.context,
            generateConversationId: state.generateConversationId,
            hasMessages: state.messages.length > 0,
            resetMessages: state.resetMessages,
            selectedLlmModel: state.selectedLlmModel,
            selectedLlmProvider: state.selectedLlmProvider,
            selectedReasoningEffort: state.selectedReasoningEffort,
            setComposerPlaceholder: state.setComposerPlaceholder,
            setContext: state.setContext,
            setSelectedLlm: state.setSelectedLlm,
            setSelectedReasoningEffort: state.setSelectedReasoningEffort,
        }))
    );
    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);
    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);
    const buildModeDisabled = useCopilotPanelStore((state) => state.buildModeDisabled);
    const compactHeader = useCopilotPanelStore((state) => state.compactHeader);
    const setCopilotPanelOpen = useCopilotPanelStore((state) => state.setCopilotPanelOpen);
    const location = useLocation();

    const connectedUser = isConnectedUserSource(source || context?.source);

    const catalogEnvironment = context?.environmentId ?? currentEnvironmentId;

    const {data: defaultModelData} = useAiDefaultModelQuery(
        {environment: String(catalogEnvironment)},
        {enabled: !connectedUser}
    );
    const {data: providerCatalogData, isLoading: isProviderCatalogLoading} = useAiProviderCatalogQuery(
        {environment: String(catalogEnvironment)},
        {enabled: !connectedUser && catalogEnvironment >= 0}
    );

    const aiProviderCatalog = providerCatalogData?.aiProviderCatalog;

    const showProviderCatalogLoader = isProviderCatalogLoading && !hasMessages;

    const showNoProvidersEnabled =
        !connectedUser && aiProviderCatalog != null && !aiProviderCatalog.some((provider) => provider.enabled);

    const suggestions = suggestionsOverride ?? getCopilotSuggestions(source ?? context?.source);

    const displayedModel =
        selectedLlmProvider != null && selectedLlmModel != null
            ? {model: selectedLlmModel, provider: selectedLlmProvider}
            : findAvailableRememberedModel(currentWorkspaceId, aiProviderCatalog);

    const displayedReasoningEffort =
        selectedReasoningEffort !== undefined ? selectedReasoningEffort : (displayedModel?.reasoningEffort ?? null);

    const handleCleanMessages = () => {
        resetMessages();
        generateConversationId();
    };

    const closeGlobalPanel = useCallback(() => {
        const {
            context: currentContext,
            globalPanelConversationToken,
            restoreConversationState,
            setGlobalPanelConversationToken,
        } = useCopilotStore.getState();

        if (globalPanelConversationToken) {
            restoreConversationState(globalPanelConversationToken);
        } else {
            setContext({
                mode: isWorkflowEditorSource(currentContext.source) ? currentContext.mode : MODE.ASK,
                parameters: {},
                source: Source.WORKFLOW_EDITOR,
            });
            setComposerPlaceholder(undefined);
        }

        setGlobalPanelConversationToken(null);
        setCopilotPanelOpen(false);
    }, [setComposerPlaceholder, setContext, setCopilotPanelOpen]);

    const handleCloseClick = () => {
        if (onClose) {
            onClose();
        } else {
            closeGlobalPanel();
        }
    };

    const previousPathnameRef = useRef(location.pathname);

    useEffect(() => {
        if (previousPathnameRef.current === location.pathname) {
            return;
        }

        previousPathnameRef.current = location.pathname;

        const {keepConversationOnNavigation, setKeepConversationOnNavigation} = useCopilotStore.getState();

        if (keepConversationOnNavigation) {
            setKeepConversationOnNavigation(false);

            return;
        }

        generateConversationId();
        resetMessages();

        if (!onClose) {
            closeGlobalPanel();
        }
    }, [closeGlobalPanel, generateConversationId, location.pathname, onClose, resetMessages]);

    return (
        <div
            className={twMerge(
                'relative h-full min-h-[50vh] w-[450px]',
                transparent ? 'bg-background' : 'bg-surface-main',
                className
            )}
        >
            {!hideHeader && (
                <div
                    className={twMerge(
                        'flex items-center justify-between',
                        compactHeader ? 'px-4 py-2.5' : 'p-4',
                        headerClassName
                    )}
                >
                    <div className="flex items-center gap-2">
                        <h4>AI Copilot</h4>

                        <BetaBadge />
                    </div>

                    <div className="flex items-center gap-1">
                        <Tooltip>
                            <TooltipTrigger asChild>
                                <Button
                                    icon={<MessageSquareXIcon />}
                                    onClick={handleCleanMessages}
                                    size="icon"
                                    variant="ghost"
                                />
                            </TooltipTrigger>

                            <TooltipContent>Clean messages</TooltipContent>
                        </Tooltip>

                        <Button
                            aria-label="Close Copilot panel"
                            icon={<XIcon />}
                            onClick={handleCloseClick}
                            size="icon"
                            variant="ghost"
                        />
                    </div>
                </div>
            )}

            <div className={twMerge('absolute inset-x-0 -bottom-3 -mx-1', hideHeader ? 'top-0' : 'top-16')}>
                {showProviderCatalogLoader && (
                    <div className="flex h-full items-center justify-center">
                        <LoadingDots />
                    </div>
                )}

                {showNoProvidersEnabled && (
                    <NoAiProvidersEmptyState
                        className="h-full overflow-y-auto px-6"
                        description="The AI Copilot needs a model from an AI provider, such as OpenAI or Anthropic. Set one up for this environment before you start chatting."
                    />
                )}

                {!showProviderCatalogLoader && !showNoProvidersEnabled && (
                    <CopilotRuntimeProvider source={source} suggestions={suggestions}>
                        <Thread
                            assistantMessageActions={
                                connectedUser ? null : (
                                    <AiChatFeedbackButtons
                                        reportable={hasCopilotTools(source ?? context?.source, context?.mode)}
                                    />
                                )
                            }
                            composerActions={
                                !source && !buildModeDisabled ? (
                                    <ModeSwitch
                                        build={context?.mode === MODE.BUILD}
                                        onBuildChange={(build) =>
                                            setContext({...context, mode: build ? MODE.BUILD : MODE.ASK})
                                        }
                                    />
                                ) : null
                            }
                            composerPlaceholder={composerPlaceholder}
                            dataComponents={aiChatDataComponents}
                            leadingComposerActions={
                                !connectedUser && currentWorkspaceId != null ? (
                                    <ModelPicker
                                        defaultModel={defaultModelData?.aiDefaultModel?.model ?? null}
                                        defaultProvider={defaultModelData?.aiDefaultModel?.provider ?? null}
                                        environment={catalogEnvironment}
                                        onChange={(provider, model) => {
                                            writeLastUsedModel(
                                                currentWorkspaceId,
                                                provider,
                                                model,
                                                displayedReasoningEffort
                                            );
                                            setSelectedReasoningEffort(displayedReasoningEffort);
                                            setSelectedLlm(provider, model);
                                        }}
                                        onReasoningEffortChange={(reasoningEffort) => {
                                            writeLastUsedReasoningEffort(currentWorkspaceId, reasoningEffort);
                                            setSelectedReasoningEffort(reasoningEffort);
                                        }}
                                        selectedModel={displayedModel?.model ?? null}
                                        selectedProvider={displayedModel?.provider ?? null}
                                        selectedReasoningEffort={displayedReasoningEffort}
                                    />
                                ) : null
                            }
                            transparent={transparent}
                        />
                    </CopilotRuntimeProvider>
                )}
            </div>
        </div>
    );
};

const CopilotPanel = ({className, headerClassName, onClose, open, source}: CopilotPanelProps) => {
    const [shouldRender, setShouldRender] = useState(open);
    const [isVisible, setIsVisible] = useState(open);

    const isSlideAnimation = className?.split(/\s+/).some((cls) => cls === 'fixed' || cls === 'absolute');

    const contentClassName = isSlideAnimation
        ? twMerge(
              'transition-transform duration-300 ease-in-out',
              isVisible ? 'translate-x-0' : 'translate-x-full',
              className
          )
        : className;

    useEffect(() => {
        let outerRafId: number | undefined;
        let innerRafId: number | undefined;
        let timerId: ReturnType<typeof setTimeout> | undefined;

        if (open) {
            setShouldRender(true);

            outerRafId = requestAnimationFrame(() => {
                innerRafId = requestAnimationFrame(() => {
                    setIsVisible(true);
                });
            });
        } else {
            setIsVisible(false);

            timerId = setTimeout(() => setShouldRender(false), ANIMATION_DURATION_MS);
        }

        return () => {
            if (outerRafId !== undefined) {
                cancelAnimationFrame(outerRafId);
            }

            if (innerRafId !== undefined) {
                cancelAnimationFrame(innerRafId);
            }

            if (timerId !== undefined) {
                clearTimeout(timerId);
            }
        };
    }, [open]);

    return (
        <CopilotPanelBoundary open={open}>
            <div
                className={twMerge(
                    'overflow-hidden',
                    !isSlideAnimation && 'h-full shrink-0 transition-[width] duration-300 ease-in-out',
                    !isSlideAnimation && (isVisible ? 'w-[450px]' : 'w-0')
                )}
            >
                {shouldRender && (
                    <CopilotPanelContent
                        className={contentClassName}
                        headerClassName={headerClassName}
                        onClose={onClose}
                        source={source}
                    />
                )}
            </div>
        </CopilotPanelBoundary>
    );
};

export default CopilotPanel;
