import {HistoryIcon, XIcon} from 'lucide-react';
import {useContext, useEffect, useLayoutEffect, useMemo, useRef, useState} from 'react';

import {LOADING_CHAT_TEXT, NO_MEMORY_TEXT, getEndText} from '../../shared/chat/chatTexts';
import {ChatBox, type ChatDraftI} from './ChatBox';
import {ChatButton} from './ChatButton';
import {ChatList} from './ChatList';
import {ChatThread} from './ChatThread';
import {ChatLinkContext} from './chatLinkContext';
import {EarlyInputGuardContext} from './earlyInputGuardContext';
import {useAppChat} from './useAppChat';
import {useChatFiles} from './useChatFiles';

import type {ChatFileI} from '../../shared/chat/chatTypes';
import type {ChatOpeningI} from '../../shared/chatRequest';

export interface ChatPaneProps {
    agentKey: string;
    instanceId: string;
    isPreview: boolean;
    isShown: boolean;
    onAnswered: () => void;
    onClose: () => void;
    onOpenLink: (address: URL) => void;
    onSessionEnded: () => void;
    opening?: ChatOpeningI;
    publicUrl?: string;
    suggestions: string[];
}

const EMPTY_DRAFT: ChatDraftI = {text: ''};

const ChatPane = ({
    agentKey,
    instanceId,
    isPreview,
    isShown,
    onAnswered,
    onClose,
    onOpenLink,
    onSessionEnded,
    opening,
    publicUrl,
    suggestions,
}: ChatPaneProps) => {
    const [draft, setDraft] = useState(EMPTY_DRAFT);
    const [focusedPart, setFocusedPart] = useState<'box' | 'other' | undefined>(undefined);
    const [isListShown, setIsListShown] = useState(false);
    const [openingCount, setOpeningCount] = useState<number | undefined>(undefined);
    const [shownSuggestions, setShownSuggestions] = useState<string[] | undefined>(undefined);

    const {
        agent,
        conversationId,
        conversations,
        deleteConversation,
        error,
        isConnecting,
        isLoading,
        isLoadingConversations,
        isSending,
        isWorking,
        listError,
        loadConversations,
        messages,
        newChat,
        openConversation,
        reload,
        send,
        stop: stopAnswer,
    } = useAppChat({
        agentKey,
        instanceId,
        isPreview,
        onAnswered,
        onFilesMissing: () => markFilesMissing(),
        onSessionEnded,
    });

    const {
        addFiles,
        dropFiles,
        error: fileError,
        files,
        markFilesMissing,
        removeFile,
    } = useChatFiles({agentKey, instanceId, limits: agent?.fileLimits, onSessionEnded});

    const focusAfterViewRef = useRef<'box' | 'list' | undefined>(undefined);
    const listButtonRef = useRef<HTMLButtonElement>(null);
    const paneRef = useRef<HTMLElement>(null);

    const guard = useContext(EarlyInputGuardContext);

    const announcement = useAnnouncement(messages.at(-1), isWorking);

    const links = useMemo(() => ({onOpenLink, publicUrl}), [onOpenLink, publicUrl]);

    const isEmpty = agent !== undefined && messages.length === 0;

    if (isEmpty && !shownSuggestions) {
        setShownSuggestions(suggestions);
    }

    if (opening && opening.count !== openingCount) {
        setOpeningCount(opening.count);

        if (!focusedPart) {
            setIsListShown(false);
        }

        if (opening.draft !== undefined && draft.text === '' && files.length === 0 && focusedPart !== 'box') {
            setDraft({isSuggestion: true, text: opening.draft});
        }
    } else if (!isShown && draft.isSuggestion && !draft.isEdited) {
        setDraft(EMPTY_DRAFT);
    }

    const showList = () => {
        loadConversations();

        setIsListShown(true);
    };

    const showChat = (focusTarget: 'box' | 'list') => {
        focusAfterViewRef.current = focusTarget;

        setIsListShown(false);
    };

    const openEarlierChat = async (id: string) => {
        if (await openConversation(id)) {
            showChat('box');
        }
    };

    const startNewChat = () => {
        newChat();

        setShownSuggestions(suggestions);
    };

    const sendDraft = async () => {
        const sentFiles = files.map(({storedFile}) => storedFile).filter((file): file is ChatFileI => !!file);

        const isSent = await send(draft.text, sentFiles);

        if (isSent) {
            dropFiles(sentFiles);

            setDraft((currentDraft) => (currentDraft.text === draft.text ? EMPTY_DRAFT : currentDraft));
        }
    };

    const restartGuard = guard?.restart;

    useLayoutEffect(() => {
        if (isShown) {
            restartGuard?.();
        }
    }, [isListShown, isLoading, isShown, isWorking, restartGuard]);

    useLayoutEffect(() => {
        if (focusAfterViewRef.current === 'box') {
            paneRef.current?.querySelector('textarea')?.focus();
        } else if (focusAfterViewRef.current === 'list') {
            listButtonRef.current?.focus();
        }

        focusAfterViewRef.current = undefined;
    }, [isListShown]);

    return (
        <ChatLinkContext.Provider value={links}>
            <section
                aria-label="Chat"
                className="flex h-full min-h-0 flex-col"
                onBlur={() => setFocusedPart(undefined)}
                onFocus={({target}) => setFocusedPart(target instanceof HTMLTextAreaElement ? 'box' : 'other')}
                ref={paneRef}
            >
                <header className="flex shrink-0 items-center gap-2 border-b border-stroke-neutral-secondary py-2 pr-2 pl-4">
                    <h2 className="min-w-0 flex-1 truncate text-sm font-semibold">{agent?.label ?? 'Chat'}</h2>

                    {agent && !isListShown && (
                        <ChatButton
                            aria-label="Earlier chats"
                            icon={<HistoryIcon />}
                            onClick={showList}
                            ref={listButtonRef}
                            size="iconSm"
                            title="Earlier chats"
                            variant="ghost"
                        />
                    )}

                    <ChatButton
                        disabled={isListShown || isSending || isWorking || messages.length === 0}
                        label="New chat"
                        onClick={startNewChat}
                        size="sm"
                        variant="ghost"
                    />

                    <ChatButton
                        aria-label="Close chat"
                        icon={<XIcon />}
                        onClick={onClose}
                        size="iconSm"
                        title="Close chat"
                        variant="ghost"
                    />
                </header>

                {isListShown && (
                    <ChatList
                        conversationId={conversationId}
                        conversations={conversations}
                        error={listError}
                        isLoading={isLoadingConversations}
                        isSending={isSending}
                        isWorking={isWorking}
                        onBack={() => showChat('list')}
                        onDelete={deleteConversation}
                        onOpen={(id) => void openEarlierChat(id)}
                        onReload={loadConversations}
                    />
                )}

                {!isListShown && (
                    <>
                        <ChatThread
                            instanceId={instanceId}
                            isConnecting={isConnecting}
                            isWorking={isWorking}
                            messages={messages}
                        >
                            {isLoading && !agent && (
                                <p className="text-sm text-content-neutral-secondary">{LOADING_CHAT_TEXT}</p>
                            )}

                            {isEmpty && (
                                <div className="m-auto flex w-full flex-col items-center gap-3 text-center">
                                    {!agent.remembers && (
                                        <p className="text-sm text-content-neutral-secondary">{NO_MEMORY_TEXT}</p>
                                    )}

                                    {shownSuggestions?.map((suggestion, index) => (
                                        <ChatButton
                                            className="h-auto max-w-full py-1.5 text-left whitespace-normal"
                                            key={index}
                                            label={suggestion}
                                            onClick={() => setDraft({isSuggestion: true, text: suggestion})}
                                            size="sm"
                                            variant="outline"
                                        />
                                    ))}
                                </div>
                            )}

                            {error && (
                                <div className="flex flex-wrap items-center gap-2 text-sm">
                                    <p className="text-content-destructive-primary" role="alert">
                                        {error}
                                    </p>

                                    {!agent && (
                                        <ChatButton label="Try again" onClick={reload} size="sm" variant="outline" />
                                    )}
                                </div>
                            )}
                        </ChatThread>

                        <ChatBox
                            draft={draft}
                            fileError={fileError}
                            files={files}
                            isDisabled={!agent || isSending}
                            isSending={isSending}
                            isWorking={isWorking}
                            onAddFiles={addFiles}
                            onChange={setDraft}
                            onRemoveFile={removeFile}
                            onSend={() => void sendDraft()}
                            onStop={stopAnswer}
                        />
                    </>
                )}

                <p className="sr-only" role="status">
                    {announcement}
                </p>
            </section>
        </ChatLinkContext.Provider>
    );
};

function useAnnouncement(lastMessage: Parameters<typeof getEndText>[0] | undefined, isWorking: boolean) {
    const [announcement, setAnnouncement] = useState('');

    const wasWorkingRef = useRef(false);

    useEffect(() => {
        if (isWorking) {
            setAnnouncement('');
        } else if (wasWorkingRef.current && lastMessage) {
            setAnnouncement(getEndText(lastMessage) ?? 'The answer is finished.');
        }

        wasWorkingRef.current = isWorking;
    }, [isWorking, lastMessage]);

    return announcement;
}

export default ChatPane;
