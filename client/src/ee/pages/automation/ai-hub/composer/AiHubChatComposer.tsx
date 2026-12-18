import Badge from '@/components/Badge/Badge';
import Button from '@/components/Button/Button';
import {isWebhookBridgedChat} from '@/ee/pages/automation/ai-hub/chats/aiHubChat';
import useCurrentAiHubChat from '@/ee/pages/automation/ai-hub/chats/hooks/useCurrentAiHubChat';
import {isWorkspaceIdKnown} from '@/ee/pages/automation/ai-hub/chats/isWorkspaceIdKnown';
import {hasPendingToolApproval} from '@/ee/pages/automation/ai-hub/chats/pendingToolApproval';
import AiHubComposer from '@/ee/pages/automation/ai-hub/composer/AiHubComposer';
import {usePushToTalk} from '@/ee/pages/automation/ai-hub/composer/hooks/usePushToTalk';
import useRemoveContextTab from '@/ee/pages/automation/ai-hub/composer/hooks/useRemoveContextTab';
import {
    aiHubComposerStore,
    useAiHubComposerStore,
} from '@/ee/pages/automation/ai-hub/composer/stores/useAiHubComposerStore';
import {
    AI_HUB_RESOURCES,
    AI_HUB_RESOURCE_LABELS,
    isResourceTab,
} from '@/ee/pages/automation/ai-hub/resources/aiHubResources';
import {
    isChatRunning,
    useAiHubRunStateStore,
} from '@/ee/pages/automation/ai-hub/runtime-providers/stores/useAiHubRunStateStore';
import {MODE, useAiHubStore} from '@/ee/pages/automation/ai-hub/stores/useAiHubStore';
import {
    AiHubResourceTabKindType,
    AiHubTabKindType,
    isTabInContext,
    useAiHubTabsStore,
} from '@/ee/pages/automation/ai-hub/stores/useAiHubTabsStore';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import ModeSwitch from '@/shared/components/ModeSwitch/ModeSwitch';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {ComposerPrimitive, useAui} from '@assistant-ui/react';
import {ArrowUpIcon, Loader2Icon, MicIcon, SquareIcon, XIcon} from 'lucide-react';
import {KeyboardEvent, ReactNode, useCallback, useEffect, useMemo, useRef} from 'react';
import {toast} from 'sonner';
import {twMerge} from 'tailwind-merge';

interface AiHubChatComposerPropsI {
    modelPicker?: ReactNode;
}

const KIND_LABELS: Record<AiHubTabKindType, string> = {
    ...AI_HUB_RESOURCE_LABELS,
    aiAgent: 'AI Agent',
    codeWorkflow: 'Code Workflow',
    customComponent: 'Custom Component',
    dataTable: 'Data Table',
    workflow: 'Workflow',
};

const KIND_BADGE_CLASSES: Record<Exclude<AiHubTabKindType, AiHubResourceTabKindType>, string> = {
    aiAgent: 'bg-violet-100 text-violet-700 dark:bg-violet-950 dark:text-violet-300',
    codeWorkflow: 'bg-sky-100 text-sky-700 dark:bg-sky-950 dark:text-sky-300',
    customComponent: 'bg-emerald-100 text-emerald-700 dark:bg-emerald-950 dark:text-emerald-300',
    dataTable: 'bg-emerald-100 text-emerald-700 dark:bg-emerald-950 dark:text-emerald-300',
    workflow: 'bg-amber-100 text-amber-700 dark:bg-amber-950 dark:text-amber-300',
};

const AiHubChatComposer = ({modelPicker}: AiHubChatComposerPropsI) => {
    const atMentionTextareaRef = useRef<HTMLTextAreaElement | null>(null);
    const previousChatIdRef = useRef<string | undefined>(undefined);

    const resourcePickerOpen = useAiHubComposerStore((state) => state.resourcePickerOpen);
    const chatId = useAiHubStore((state) => state.chatId);
    const mode = useAiHubStore((state) => state.mode);
    const pendingToolApproval = useAiHubStore((state) => hasPendingToolApproval(state.messages));
    const setMode = useAiHubStore((state) => state.setMode);
    const isRunning = useAiHubRunStateStore((state) => isChatRunning(state, chatId));
    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);
    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);
    const openTabs = useAiHubTabsStore((state) => state.openTabs);

    const currentChat = useCurrentAiHubChat();
    const removeContextTab = useRemoveContextTab();

    const aui = useAui();

    const handlePushToTalkError = useCallback((error: Error) => {
        if (error.name === 'NotAllowedError' || error.name === 'SecurityError') {
            toast.error('Microphone access was denied. Allow microphone access in your browser to use voice input.');

            return;
        }

        toast.error(`Voice input failed: ${error.message}`);
    }, []);

    const {
        isRecording: isVoiceRecording,
        isStarting: isVoiceStarting,
        isTranscribing: isVoiceTranscribing,
        start: startPushToTalk,
        stop: stopPushToTalk,
    } = usePushToTalk({
        chatId,
        environmentId: currentEnvironmentId,
        onError: handlePushToTalkError,
        onTranscript: (text) => {
            const currentText = aui.composer.getState().text;

            aui.composer.setText(currentText ? `${currentText} ${text}` : text);
        },
        workspaceId: currentWorkspaceId,
    });

    const isWorkflowChat = isWebhookBridgedChat(currentChat?.kind);

    const contextTabs = useMemo(() => openTabs.filter(isTabInContext), [openTabs]);

    const handleMicClick = useCallback(() => {
        if (isVoiceRecording) {
            stopPushToTalk();
        } else {
            void startPushToTalk();
        }
    }, [isVoiceRecording, startPushToTalk, stopPushToTalk]);

    const handleKeyDown = useCallback(
        (event: KeyboardEvent<HTMLTextAreaElement>) => {
            if (event.key === '@' && !isWorkflowChat) {
                const textarea = event.currentTarget;
                const caret = textarea.selectionStart;
                const atWordBoundary = caret === 0 || /\s/.test(textarea.value.charAt(caret - 1));

                if (atWordBoundary) {
                    event.preventDefault();

                    atMentionTextareaRef.current = textarea;

                    aiHubComposerStore.getState().setResourcePickerOpen(true);

                    return;
                }
            }

            if (event.key !== 'Enter' || !event.altKey || event.shiftKey) {
                return;
            }

            event.preventDefault();

            const textarea = event.currentTarget;
            const selectionStart = textarea.selectionStart;
            const currentValue = textarea.value;

            const nativeInputValueSetter = Object.getOwnPropertyDescriptor(
                window.HTMLTextAreaElement.prototype,
                'value'
            )?.set;

            nativeInputValueSetter?.call(
                textarea,
                currentValue.substring(0, selectionStart) + '\n' + currentValue.substring(textarea.selectionEnd)
            );

            textarea.dispatchEvent(new Event('input', {bubbles: true}));

            requestAnimationFrame(() => {
                textarea.selectionStart = selectionStart + 1;
                textarea.selectionEnd = selectionStart + 1;
            });
        },
        [isWorkflowChat]
    );

    const isWorkspaceReady = isWorkspaceIdKnown(currentWorkspaceId);

    const placeholder = pendingToolApproval
        ? 'Approve or reject the tool call above, or send a message to withdraw it...'
        : 'Send a message...';

    useEffect(() => {
        if (
            previousChatIdRef.current !== undefined &&
            previousChatIdRef.current !== chatId &&
            aui.composer.getState().text
        ) {
            aui.composer.setText('');
        }

        previousChatIdRef.current = chatId;
    }, [aui, chatId]);

    useEffect(() => {
        if (resourcePickerOpen || atMentionTextareaRef.current == null) {
            return;
        }

        const textarea = atMentionTextareaRef.current;

        atMentionTextareaRef.current = null;

        requestAnimationFrame(() => textarea.focus());
    }, [resourcePickerOpen]);

    return (
        <div className="mx-auto flex w-full max-w-[var(--thread-max-width,44.5rem)] flex-col gap-2 px-3 pb-2">
            <ComposerPrimitive.Root className="flex w-full flex-col rounded-2xl border border-border bg-muted/40 shadow-sm focus-within:border-foreground/20">
                {contextTabs.length > 0 && (
                    <div className="flex flex-wrap gap-1.5 px-3 pt-2" data-testid="reference-chips">
                        {contextTabs.map((tab) => (
                            <Badge
                                className={twMerge(
                                    'flex max-w-80 min-w-0 items-center gap-1 border-transparent px-2 py-0.5 text-xs font-normal',
                                    isResourceTab(tab)
                                        ? AI_HUB_RESOURCES[tab.kind].badgeClassName
                                        : KIND_BADGE_CLASSES[tab.kind]
                                )}
                                key={tab.id}
                                styleType="outline-outline"
                            >
                                <span className="shrink-0 font-medium">{KIND_LABELS[tab.kind]}:</span>

                                <span className="min-w-0 truncate" title={tab.name}>
                                    {tab.name}
                                </span>

                                <button
                                    aria-label={`Remove ${tab.name}`}
                                    className="ml-0.5 shrink-0 cursor-pointer rounded hover:opacity-75"
                                    onClick={() => removeContextTab(tab)}
                                    type="button"
                                >
                                    <XIcon className="size-3" />
                                </button>
                            </Badge>
                        ))}
                    </div>
                )}

                <ComposerPrimitive.Input
                    aria-label="Message input"
                    autoFocus
                    className="max-h-32 min-h-12 w-full resize-none border-0 bg-transparent px-4 pt-2 pb-1 text-sm ring-0 outline-none placeholder:text-muted-foreground"
                    disabled={isRunning || !isWorkspaceReady}
                    onKeyDown={handleKeyDown}
                    placeholder={placeholder}
                    rows={1}
                />

                <div className="flex items-center justify-between gap-1 px-2 pb-2">
                    <div className="flex min-w-0 items-center gap-1">
                        {modelPicker}

                        {!isWorkflowChat && <AiHubComposer />}
                    </div>

                    <div className="flex shrink-0 items-center gap-2">
                        <ModeSwitch
                            build={mode === MODE.BUILD}
                            onBuildChange={(build) => setMode(build ? MODE.BUILD : MODE.ASK)}
                        />

                        <Button
                            aria-label={isVoiceRecording ? 'Stop voice input' : 'Start voice input'}
                            className="size-8 rounded-full"
                            disabled={isVoiceStarting || isVoiceTranscribing || !isWorkspaceReady}
                            icon={
                                isVoiceTranscribing ? (
                                    <Loader2Icon className="size-4 animate-spin" />
                                ) : isVoiceRecording ? (
                                    <SquareIcon className="size-3.5 animate-pulse fill-current text-content-destructive" />
                                ) : (
                                    <MicIcon className="size-4" />
                                )
                            }
                            onClick={handleMicClick}
                            size="icon"
                            type="button"
                            variant="ghost"
                        />

                        {isRunning ? (
                            <ComposerPrimitive.Cancel asChild>
                                <Button
                                    aria-label="Stop generating"
                                    className="size-8 rounded-full"
                                    icon={<SquareIcon className="size-3.5 fill-current" />}
                                    size="icon"
                                    type="button"
                                    variant="default"
                                />
                            </ComposerPrimitive.Cancel>
                        ) : (
                            <ComposerPrimitive.Send asChild>
                                <Button
                                    aria-label="Send message"
                                    className="size-8 rounded-full"
                                    disabled={!isWorkspaceReady}
                                    icon={<ArrowUpIcon className="size-4" />}
                                    size="icon"
                                    type="submit"
                                    variant="default"
                                />
                            </ComposerPrimitive.Send>
                        )}
                    </div>
                </div>
            </ComposerPrimitive.Root>
        </div>
    );
};

export default AiHubChatComposer;
