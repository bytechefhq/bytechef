import {useContext, useEffect, useLayoutEffect, useMemo, useRef, useState} from 'react';

import {ChatBox, type ChatDraftI} from './ChatBox';
import {ChatButton} from './ChatButton';
import {ChatThread} from './ChatThread';
import {ChatLinkContext} from './chatLinkContext';
import {LOADING_CHAT_TEXT, NO_MEMORY_TEXT, getEndText} from './chatMessages';
import {EarlyInputGuardContext} from './earlyInputGuardContext';
import {useAppChat} from './useAppChat';

export interface ChatPaneProps {
    agentKey: string;
    instanceId: string;
    isPreview: boolean;
    isShown: boolean;
    onAnswered: () => void;
    onOpenLink: (address: URL) => void;
    onSessionEnded: () => void;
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
    onOpenLink,
    onSessionEnded,
    publicUrl,
    suggestions,
}: ChatPaneProps) => {
    const [draft, setDraft] = useState(EMPTY_DRAFT);
    const [shownSuggestions, setShownSuggestions] = useState<string[] | undefined>(undefined);

    const {
        agent,
        error,
        isConnecting,
        isLoading,
        isSending,
        isWorking,
        messages,
        newChat,
        reload,
        send,
        stop: stopAnswer,
    } = useAppChat({agentKey, instanceId, isPreview, onAnswered, onSessionEnded});

    const guard = useContext(EarlyInputGuardContext);

    const announcement = useAnnouncement(messages.at(-1), isWorking);

    const links = useMemo(() => ({onOpenLink, publicUrl}), [onOpenLink, publicUrl]);

    const isEmpty = agent !== undefined && messages.length === 0;

    if (isEmpty && !shownSuggestions) {
        setShownSuggestions(suggestions);
    }

    const startNewChat = () => {
        newChat();

        setShownSuggestions(suggestions);
    };

    const sendDraft = async () => {
        const isSent = await send(draft.text);

        if (isSent) {
            setDraft((currentDraft) => (currentDraft.text === draft.text ? EMPTY_DRAFT : currentDraft));
        }
    };

    const restartGuard = guard?.restart;

    useLayoutEffect(() => {
        if (isShown) {
            restartGuard?.();
        }
    }, [isLoading, isShown, isWorking, restartGuard]);

    return (
        <ChatLinkContext.Provider value={links}>
            <section aria-label="Chat" className="flex h-full min-h-0 flex-col">
                <header className="flex shrink-0 items-center gap-2 border-b border-stroke-neutral-secondary px-4 py-2">
                    <h2 className="min-w-0 flex-1 truncate text-sm font-semibold">{agent?.label ?? 'Chat'}</h2>

                    <ChatButton
                        disabled={isSending || isWorking || messages.length === 0}
                        label="New chat"
                        onClick={startNewChat}
                        size="sm"
                        variant="ghost"
                    />
                </header>

                <ChatThread isConnecting={isConnecting} isWorking={isWorking} messages={messages}>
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

                            {!agent && <ChatButton label="Try again" onClick={reload} size="sm" variant="outline" />}
                        </div>
                    )}
                </ChatThread>

                <ChatBox
                    draft={draft}
                    isDisabled={!agent || isSending}
                    isWorking={isWorking}
                    onChange={setDraft}
                    onSend={() => void sendDraft()}
                    onStop={stopAnswer}
                />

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
