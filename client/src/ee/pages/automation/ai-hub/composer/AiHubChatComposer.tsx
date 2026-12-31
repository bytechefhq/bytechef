import Badge from '@/components/Badge/Badge';
import Button from '@/components/Button/Button';
import {isWebhookBridgedChat} from '@/ee/pages/automation/ai-hub/chats/aiHubChat';
import useCurrentAiHubChat from '@/ee/pages/automation/ai-hub/chats/hooks/useCurrentAiHubChat';
import {isWorkspaceIdKnown} from '@/ee/pages/automation/ai-hub/chats/isWorkspaceIdKnown';
import {hasPendingToolApproval} from '@/ee/pages/automation/ai-hub/chats/pendingToolApproval';
import AiHubComposer from '@/ee/pages/automation/ai-hub/composer/AiHubComposer';
import AiHubComposerDropZone from '@/ee/pages/automation/ai-hub/composer/AiHubComposerDropZone';
import SkillPickerMenu from '@/ee/pages/automation/ai-hub/composer/SkillPickerMenu';
import {
    ATTACHMENT_ACCEPT,
    useAiHubAttachmentUpload,
} from '@/ee/pages/automation/ai-hub/composer/hooks/useAiHubAttachmentUpload';
import {usePushToTalk} from '@/ee/pages/automation/ai-hub/composer/hooks/usePushToTalk';
import useRemoveContextTab from '@/ee/pages/automation/ai-hub/composer/hooks/useRemoveContextTab';
import {
    AiHubSelectedSkillI,
    aiHubComposerStore,
    getSkillOnlyTurnText,
    useAiHubComposerStore,
} from '@/ee/pages/automation/ai-hub/composer/stores/useAiHubComposerStore';
import {
    AI_HUB_RESOURCES,
    AI_HUB_RESOURCE_LABELS,
    isResourceTab,
} from '@/ee/pages/automation/ai-hub/resources/aiHubResources';
import removeAppSelection from '@/ee/pages/automation/ai-hub/resources/removeAppSelection';
import {
    isChatRunning,
    useAiHubRunStateStore,
} from '@/ee/pages/automation/ai-hub/runtime-providers/stores/useAiHubRunStateStore';
import {useAiHubAppSelectionStore} from '@/ee/pages/automation/ai-hub/stores/useAiHubAppSelectionStore';
import {MODE, useAiHubStore} from '@/ee/pages/automation/ai-hub/stores/useAiHubStore';
import {
    AiHubResourceTabKindType,
    AiHubTabKindType,
    getActiveAppId,
    isTabInContext,
    useAiHubTabsStore,
} from '@/ee/pages/automation/ai-hub/stores/useAiHubTabsStore';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import ModeSwitch from '@/shared/components/ModeSwitch/ModeSwitch';
import {useHasWorkspaceScope} from '@/shared/hooks/useHasWorkspaceScope';
import {useAiSkillsQuery} from '@/shared/middleware/graphql';
import {useApplicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {ComposerPrimitive, useAui} from '@assistant-ui/react';
import {ArrowUpIcon, Loader2Icon, MicIcon, PaperclipIcon, RotateCcwIcon, SquareIcon, XIcon} from 'lucide-react';
import {
    ChangeEvent,
    ClipboardEvent,
    FormEvent,
    KeyboardEvent,
    ReactNode,
    SyntheticEvent,
    useCallback,
    useEffect,
    useMemo,
    useRef,
    useState,
} from 'react';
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

interface SlashSkillTokenI {
    end: number;
    query: string;
    start: number;
}

const getSlashSkillToken = (text: string, caret: number): SlashSkillTokenI | null => {
    let start = caret;

    while (start > 0 && !/\s/.test(text.charAt(start - 1))) {
        start--;
    }

    if (start === caret || text.charAt(start) !== '/') {
        return null;
    }

    let end = caret;

    while (end < text.length && !/\s/.test(text.charAt(end))) {
        end++;
    }

    return {end, query: text.slice(start + 1, caret), start};
};

const getTextareaSlashSkillToken = (textarea: HTMLTextAreaElement): SlashSkillTokenI | null => {
    if (textarea.selectionStart !== textarea.selectionEnd) {
        return null;
    }

    return getSlashSkillToken(textarea.value, textarea.selectionStart);
};

const AiHubChatComposer = ({modelPicker}: AiHubChatComposerPropsI) => {
    const [highlightedSkillIndex, setHighlightedSkillIndex] = useState(0);
    const [skillDescriptionSource, setSkillDescriptionSource] = useState<'keyboard' | 'pointer' | null>(null);

    const atMentionTextareaRef = useRef<HTMLTextAreaElement | null>(null);
    const composerRootRef = useRef<HTMLFormElement | null>(null);
    const dismissedSlashStartRef = useRef<number | null>(null);
    const fileInputRef = useRef<HTMLInputElement | null>(null);
    const messageInputRef = useRef<HTMLTextAreaElement | null>(null);
    const previousChatIdRef = useRef<string | undefined>(undefined);

    const resourcePickerOpen = useAiHubComposerStore((state) => state.resourcePickerOpen);
    const selectedSkills = useAiHubComposerStore((state) => state.selectedSkills);
    const skillQuery = useAiHubComposerStore((state) => state.skillQuery);
    const addSelectedSkill = useAiHubComposerStore((state) => state.addSelectedSkill);
    const removeSelectedSkill = useAiHubComposerStore((state) => state.removeSelectedSkill);
    const setSkillQuery = useAiHubComposerStore((state) => state.setSkillQuery);
    const chatId = useAiHubStore((state) => state.chatId);
    const mode = useAiHubStore((state) => state.mode);
    const pendingToolApproval = useAiHubStore((state) => hasPendingToolApproval(state.messages));
    const setMode = useAiHubStore((state) => state.setMode);
    const isRunning = useAiHubRunStateStore((state) => isChatRunning(state, chatId));
    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);
    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);
    const activeAppId = useAiHubTabsStore(getActiveAppId);
    const openTabs = useAiHubTabsStore((state) => state.openTabs);
    const assetFileEnabled = useApplicationInfoStore((state) => state.assetFile.enabled);

    const canCreateAssetFile = useHasWorkspaceScope(currentWorkspaceId, 'ASSET_FILE_CREATE');
    const appSelection = useAiHubAppSelectionStore((state) =>
        activeAppId ? state.selections[activeAppId] : undefined
    );

    const currentChat = useCurrentAiHubChat();
    const removeContextTab = useRemoveContextTab();

    const {
        dismiss: dismissUpload,
        dismissAll: dismissAllUploads,
        isUploading,
        retry: retryUpload,
        upload: uploadFiles,
        uploads,
    } = useAiHubAttachmentUpload(currentWorkspaceId, currentEnvironmentId);

    const aui = useAui();

    const {data: aiSkillsData, isLoading: aiSkillsLoading} = useAiSkillsQuery(undefined, {
        enabled: skillQuery !== null,
    });

    const closeSkillMenu = useCallback(() => {
        dismissedSlashStartRef.current = null;

        aiHubComposerStore.getState().setSkillQuery(null);
    }, []);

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

            closeSkillMenu();
        },
        workspaceId: currentWorkspaceId,
    });

    const isWorkflowChat = isWebhookBridgedChat(currentChat?.kind);

    const attachmentsEnabled = assetFileEnabled && canCreateAssetFile && !isWorkflowChat;

    const contextTabs = useMemo(() => openTabs.filter(isTabInContext), [openTabs]);

    const skillMenuOpen = !isWorkflowChat && skillQuery !== null;

    const matchingSkills = useMemo(() => {
        const lowerQuery = (skillQuery ?? '').toLowerCase();

        return (aiSkillsData?.aiSkills ?? []).filter((skill) => skill.name.toLowerCase().includes(lowerQuery));
    }, [aiSkillsData, skillQuery]);

    const highlightedSkill = matchingSkills[Math.min(highlightedSkillIndex, matchingSkills.length - 1)];

    const handleMicClick = useCallback(() => {
        if (isVoiceRecording) {
            stopPushToTalk();
        } else {
            void startPushToTalk();
        }
    }, [isVoiceRecording, startPushToTalk, stopPushToTalk]);

    const updateSkillQuery = useCallback(
        (textarea: HTMLTextAreaElement) => {
            if (isWorkflowChat) {
                return;
            }

            const token = getTextareaSlashSkillToken(textarea);
            const currentSkillQuery = aiHubComposerStore.getState().skillQuery;

            if (token == null) {
                dismissedSlashStartRef.current = null;

                if (currentSkillQuery !== null) {
                    setSkillQuery(null);
                }

                return;
            }

            if (token.start === dismissedSlashStartRef.current || token.query === currentSkillQuery) {
                return;
            }

            setHighlightedSkillIndex(0);
            setSkillDescriptionSource(null);
            setSkillQuery(token.query);
        },
        [isWorkflowChat, setSkillQuery]
    );

    const handleInputChange = useCallback(
        (event: ChangeEvent<HTMLTextAreaElement>) => updateSkillQuery(event.currentTarget),
        [updateSkillQuery]
    );

    const handleInputSelect = useCallback(
        (event: SyntheticEvent<HTMLTextAreaElement>) => updateSkillQuery(event.currentTarget),
        [updateSkillQuery]
    );

    const dismissSkillMenu = useCallback(() => {
        const textarea = messageInputRef.current;

        dismissedSlashStartRef.current = textarea ? (getTextareaSlashSkillToken(textarea)?.start ?? null) : null;

        setSkillQuery(null);
    }, [setSkillQuery]);

    const handleSkillHighlight = useCallback(
        (skillId: string) => {
            const index = matchingSkills.findIndex((skill) => skill.id === skillId);

            if (index >= 0) {
                setHighlightedSkillIndex(index);
            }
        },
        [matchingSkills]
    );

    const handleSkillPointerHighlight = useCallback(
        (skillId: string) => {
            handleSkillHighlight(skillId);
            setSkillDescriptionSource('pointer');
        },
        [handleSkillHighlight]
    );

    const handleSkillPointerLeave = useCallback(() => {
        setSkillDescriptionSource((source) => (source === 'pointer' ? null : source));
    }, []);

    const handleSkillSelect = useCallback(
        (skill: AiHubSelectedSkillI) => {
            const textarea = messageInputRef.current;
            const token = textarea ? getTextareaSlashSkillToken(textarea) : null;

            if (textarea && token) {
                const textBefore = textarea.value.slice(0, token.start);
                const textAfter = textarea.value.slice(token.end);
                const nextText = textBefore + (textAfter.startsWith(' ') ? textAfter.slice(1) : textAfter);

                aui.composer.setText(nextText);

                requestAnimationFrame(() => {
                    textarea.focus();

                    if (textarea.value === nextText) {
                        textarea.setSelectionRange(token.start, token.start);
                    }
                });
            }

            dismissedSlashStartRef.current = null;

            addSelectedSkill(skill);
            setSkillQuery(null);
        },
        [addSelectedSkill, aui, setSkillQuery]
    );

    const handleFileInputChange = (event: ChangeEvent<HTMLInputElement>) => {
        uploadFiles(Array.from(event.target.files ?? []));

        event.target.value = '';
    };

    const handleInputPaste = (event: ClipboardEvent<HTMLTextAreaElement>) => {
        const files = Array.from(event.clipboardData.files);

        if (!attachmentsEnabled || files.length === 0 || event.clipboardData.getData('text/plain') !== '') {
            return;
        }

        event.preventDefault();

        uploadFiles(files);
    };

    const handleSubmit = useCallback(
        (event: FormEvent<HTMLFormElement>) => {
            if (isUploading) {
                event.preventDefault();

                return;
            }

            closeSkillMenu();

            const skillCount = aiHubComposerStore.getState().selectedSkills.length;

            if (skillCount === 0 || aui.composer.getState().text.trim() !== '') {
                return;
            }

            event.preventDefault();

            aui.composer.setText(getSkillOnlyTurnText(skillCount));
            aui.composer.send();
        },
        [aui, closeSkillMenu, isUploading]
    );

    const handleSkillMenuKeyDown = useCallback(
        (event: KeyboardEvent<HTMLTextAreaElement>): boolean => {
            const skillCount = matchingSkills.length;

            if (event.key === 'ArrowDown' || event.key === 'ArrowUp') {
                event.preventDefault();

                if (skillCount > 0) {
                    const currentIndex = Math.min(highlightedSkillIndex, skillCount - 1);
                    const step = event.key === 'ArrowDown' ? 1 : -1;

                    setHighlightedSkillIndex((currentIndex + step + skillCount) % skillCount);
                    setSkillDescriptionSource('keyboard');
                }

                return true;
            }

            if ((event.key === 'Enter' && !event.shiftKey) || event.key === 'Tab') {
                if (highlightedSkill) {
                    event.preventDefault();

                    handleSkillSelect({id: highlightedSkill.id, name: highlightedSkill.name});

                    return true;
                }

                if (event.key === 'Enter') {
                    event.preventDefault();

                    dismissSkillMenu();

                    return true;
                }

                return false;
            }

            if (event.key === 'Escape') {
                event.preventDefault();

                dismissSkillMenu();

                return true;
            }

            return false;
        },
        [dismissSkillMenu, handleSkillSelect, highlightedSkill, highlightedSkillIndex, matchingSkills.length]
    );

    const handleKeyDown = useCallback(
        (event: KeyboardEvent<HTMLTextAreaElement>) => {
            if (skillMenuOpen && !event.nativeEvent.isComposing && handleSkillMenuKeyDown(event)) {
                return;
            }

            const textarea = event.currentTarget;

            if (
                event.key === 'Backspace' &&
                !event.nativeEvent.isComposing &&
                textarea.selectionStart === 0 &&
                textarea.selectionEnd === 0 &&
                aiHubComposerStore.getState().selectedSkills.length > 0
            ) {
                event.preventDefault();

                const currentSkills = aiHubComposerStore.getState().selectedSkills;

                removeSelectedSkill(currentSkills[currentSkills.length - 1].id);

                return;
            }

            if (event.key === '@' && !isWorkflowChat) {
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
        [handleSkillMenuKeyDown, isWorkflowChat, removeSelectedSkill, skillMenuOpen]
    );

    const isWorkspaceReady = isWorkspaceIdKnown(currentWorkspaceId);
    const isSendDisabled = !isWorkspaceReady || isUploading;

    let placeholder = 'Send a message...';

    if (pendingToolApproval) {
        placeholder = 'Approve or reject the tool call above, or send a message to withdraw it...';
    } else if (selectedSkills.length > 0) {
        placeholder = 'Add instructions (optional)';
    }

    useEffect(() => {
        aiHubComposerStore.getState().setAttachmentUploading(isUploading);

        return () => aiHubComposerStore.getState().setAttachmentUploading(false);
    }, [isUploading]);

    useEffect(() => {
        if (previousChatIdRef.current !== undefined && previousChatIdRef.current !== chatId) {
            if (aui.composer.getState().text) {
                aui.composer.setText('');
            }

            closeSkillMenu();
            dismissAllUploads();
        }

        previousChatIdRef.current = chatId;
    }, [aui, chatId, closeSkillMenu, dismissAllUploads]);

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
            <AiHubComposerDropZone disabled={!attachmentsEnabled || !isWorkspaceReady} onFilesDrop={uploadFiles}>
                <ComposerPrimitive.Root
                    className="flex w-full flex-col rounded-2xl border border-border bg-muted/40 shadow-sm focus-within:border-foreground/20"
                    onSubmit={handleSubmit}
                    ref={composerRootRef}
                >
                    {(contextTabs.length > 0 || uploads.length > 0 || appSelection) && (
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

                            {activeAppId && appSelection && (
                                <Badge
                                    className={twMerge(
                                        'flex max-w-80 min-w-0 items-center gap-1 border-transparent px-2 py-0.5 text-xs font-normal',
                                        AI_HUB_RESOURCES.byteChefApp.badgeClassName
                                    )}
                                    styleType="outline-outline"
                                >
                                    <span className="shrink-0 font-medium">Selected:</span>

                                    <span className="min-w-0 truncate" title={appSelection.label}>
                                        {appSelection.label}
                                    </span>

                                    <button
                                        aria-label="Remove the selected part"
                                        className="ml-0.5 shrink-0 cursor-pointer rounded hover:opacity-75"
                                        onClick={() => void removeAppSelection(activeAppId)}
                                        type="button"
                                    >
                                        <XIcon className="size-3" />
                                    </button>
                                </Badge>
                            )}

                            {uploads.map((attachmentUpload) => (
                                <Badge
                                    className={twMerge(
                                        'flex max-w-80 min-w-0 items-center gap-1 border-transparent px-2 py-0.5 text-xs font-normal',
                                        attachmentUpload.status === 'error'
                                            ? 'bg-surface-destructive-secondary text-content-destructive'
                                            : 'bg-surface-brand-secondary text-content-brand-primary'
                                    )}
                                    key={attachmentUpload.key}
                                    styleType="outline-outline"
                                >
                                    {attachmentUpload.status === 'error' ? (
                                        <span className="shrink-0 font-medium">Failed:</span>
                                    ) : (
                                        <Loader2Icon aria-label="Uploading" className="size-3 shrink-0 animate-spin" />
                                    )}

                                    <span
                                        className="min-w-0 truncate"
                                        title={attachmentUpload.error ?? attachmentUpload.file.name}
                                    >
                                        {attachmentUpload.file.name}
                                    </span>

                                    {attachmentUpload.status === 'error' && (
                                        <button
                                            aria-label={`Retry upload of ${attachmentUpload.file.name}`}
                                            className="ml-0.5 shrink-0 cursor-pointer rounded hover:opacity-75"
                                            onClick={() => retryUpload(attachmentUpload.file)}
                                            type="button"
                                        >
                                            <RotateCcwIcon className="size-3" />
                                        </button>
                                    )}

                                    <button
                                        aria-label={`Remove ${attachmentUpload.file.name}`}
                                        className="ml-0.5 shrink-0 cursor-pointer rounded hover:opacity-75"
                                        onClick={() => dismissUpload(attachmentUpload.key)}
                                        type="button"
                                    >
                                        <XIcon className="size-3" />
                                    </button>
                                </Badge>
                            ))}
                        </div>
                    )}

                    <div className="flex w-full items-start">
                        {selectedSkills.length > 0 && (
                            <div className="flex max-w-1/2 shrink-0 flex-wrap gap-x-1 pt-2 pl-4 text-sm text-blue-500 dark:text-blue-400">
                                {selectedSkills.map((skill) => (
                                    <span aria-label={`Skill ${skill.name}`} key={skill.id}>
                                        /{skill.name}
                                    </span>
                                ))}
                            </div>
                        )}

                        <ComposerPrimitive.Input
                            aria-label="Message input"
                            autoFocus
                            className={twMerge(
                                'max-h-32 min-h-12 min-w-0 flex-1 resize-none border-0 bg-transparent px-4 pt-2 pb-1 text-sm ring-0 outline-none placeholder:text-muted-foreground',
                                selectedSkills.length > 0 && 'pl-1'
                            )}
                            disabled={isRunning || !isWorkspaceReady}
                            onChange={handleInputChange}
                            onKeyDown={handleKeyDown}
                            onPaste={handleInputPaste}
                            onSelect={handleInputSelect}
                            placeholder={placeholder}
                            ref={messageInputRef}
                            rows={1}
                        />
                    </div>

                    <div className="flex items-center justify-between gap-1 px-2 pb-2">
                        <div className="flex min-w-0 items-center gap-1">
                            {modelPicker}

                            {!isWorkflowChat && <AiHubComposer />}

                            {attachmentsEnabled && (
                                <>
                                    <Button
                                        aria-label="Attach files"
                                        className="size-8 rounded-full"
                                        disabled={!isWorkspaceReady}
                                        icon={<PaperclipIcon className="size-4" />}
                                        onClick={() => fileInputRef.current?.click()}
                                        size="icon"
                                        type="button"
                                        variant="ghost"
                                    />

                                    <input
                                        accept={ATTACHMENT_ACCEPT}
                                        aria-label="Files to attach"
                                        className="hidden"
                                        multiple
                                        onChange={handleFileInputChange}
                                        ref={fileInputRef}
                                        type="file"
                                    />
                                </>
                            )}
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
                            ) : selectedSkills.length > 0 ? (
                                <Button
                                    aria-label="Send message"
                                    className="size-8 rounded-full"
                                    disabled={isSendDisabled}
                                    icon={<ArrowUpIcon className="size-4" />}
                                    size="icon"
                                    type="submit"
                                    variant="default"
                                />
                            ) : (
                                <ComposerPrimitive.Send asChild>
                                    <Button
                                        aria-label="Send message"
                                        className="size-8 rounded-full"
                                        disabled={isSendDisabled}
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
            </AiHubComposerDropZone>

            <SkillPickerMenu
                anchorRef={composerRootRef}
                descriptionVisible={skillDescriptionSource !== null}
                highlightedSkillId={highlightedSkill?.id}
                isLoading={aiSkillsLoading}
                onDismiss={dismissSkillMenu}
                onHighlight={handleSkillHighlight}
                onPointerHighlight={handleSkillPointerHighlight}
                onPointerLeave={handleSkillPointerLeave}
                onSelect={handleSkillSelect}
                open={skillMenuOpen}
                query={skillQuery ?? ''}
                skills={matchingSkills}
            />
        </div>
    );
};

export default AiHubChatComposer;
