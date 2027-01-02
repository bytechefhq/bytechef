import {type ChatRequestI, findOpenRequest, getEndText, getRequestNote, useAgentChat} from '@bytechef/app/chat';
import {HistoryIcon, XIcon} from 'lucide-react';
import {useEffect, useLayoutEffect, useRef, useState} from 'react';

import {Button} from '@/components/ui/button';

import type {CountedOpening} from './chat';
import {ChatBox} from './chat-box';
import {ChatList} from './chat-list';
import {ChatThread} from './chat-thread';

interface ChatPaneProps {
    agent: string;
    isShown: boolean;
    onAnswered: () => void;
    onClose: () => void;
    opening?: CountedOpening;
    suggestions: string[];
}

export default function ChatPane({agent: agentKey, isShown, onAnswered, onClose, opening, suggestions}: ChatPaneProps) {
    const [isAnswered, setIsAnswered] = useState(false);
    const [isListShown, setIsListShown] = useState(false);
    const [openingCount, setOpeningCount] = useState(0);
    const [text, setText] = useState(() => readKeptText(agentKey));

    const chat = useAgentChat(agentKey, {
        onAnswered: () => {
            setIsAnswered(true);

            onAnswered();
        },
    });

    const focusAfterViewRef = useRef<'box' | 'list' | undefined>(undefined);
    const listButtonRef = useRef<HTMLButtonElement>(null);
    const paneRef = useRef<HTMLElement>(null);

    const {agent, error, isSending, isWaiting, isWorking, messages, needsSignIn} = chat;

    const lastMessage = messages.at(-1);

    const openRequest = findOpenRequest(lastMessage);

    const isBusy = isWorking && !isWaiting;
    const isEmpty = agent !== undefined && messages.length === 0;

    if (opening && opening.count !== openingCount) {
        setIsListShown(false);
        setOpeningCount(opening.count);

        if (opening.draft !== undefined && text === '') {
            setText(opening.draft);
        }
    }

    const showChat = (focusTarget: 'box' | 'list') => {
        focusAfterViewRef.current = focusTarget;

        setIsListShown(false);
    };

    const startNewChat = () => {
        setIsAnswered(false);

        chat.newChat();
    };

    const openEarlierChat = async (id: string) => {
        setIsAnswered(false);

        if (await chat.openConversation(id)) {
            showChat('box');
        }
    };

    const send = async () => {
        setIsAnswered(false);

        if (await chat.send(text)) {
            setText((currentText) => (currentText === text ? '' : currentText));
        }
    };

    useEffect(() => {
        if (isShown && openingCount > 0) {
            paneRef.current?.querySelector('textarea')?.focus();
        }
    }, [isShown, openingCount]);

    useEffect(() => {
        try {
            window.sessionStorage.removeItem(getTextKey(agentKey));
        } catch {
            return;
        }
    }, [agentKey]);

    useLayoutEffect(() => {
        if (focusAfterViewRef.current === 'box') {
            paneRef.current?.querySelector('textarea')?.focus();
        } else if (focusAfterViewRef.current === 'list') {
            listButtonRef.current?.focus();
        }

        focusAfterViewRef.current = undefined;
    }, [isListShown]);

    return (
        <section aria-label="Chat" className="flex h-full min-h-0 flex-col" ref={paneRef}>
            <header className="flex shrink-0 items-center gap-2 border-b py-2 pr-2 pl-4">
                <h2 className="min-w-0 flex-1 truncate text-sm font-semibold">{agent?.label ?? 'Chat'}</h2>

                {agent && !isListShown && (
                    <Button
                        aria-label="Earlier chats"
                        onClick={() => {
                            chat.loadConversations();

                            setIsListShown(true);
                        }}
                        ref={listButtonRef}
                        size="icon-sm"
                        title="Earlier chats"
                        type="button"
                        variant="ghost"
                    >
                        <HistoryIcon aria-hidden />
                    </Button>
                )}

                <Button
                    disabled={isListShown || isSending || isBusy || messages.length === 0}
                    onClick={startNewChat}
                    size="sm"
                    type="button"
                    variant="ghost"
                >
                    New chat
                </Button>

                <Button
                    aria-label="Close chat"
                    onClick={onClose}
                    size="icon-sm"
                    title="Close chat"
                    type="button"
                    variant="ghost"
                >
                    <XIcon aria-hidden />
                </Button>
            </header>

            {isListShown ? (
                <ChatList
                    conversationId={chat.conversationId}
                    conversations={chat.conversations}
                    error={chat.listError}
                    isLoading={chat.isLoadingConversations}
                    isSending={isSending}
                    isWorking={isBusy}
                    onBack={() => showChat('list')}
                    onDelete={chat.deleteConversation}
                    onOpen={(id) => void openEarlierChat(id)}
                    onReload={chat.loadConversations}
                />
            ) : (
                <>
                    <ChatThread
                        isAnswering={chat.isAnswering}
                        isConnecting={chat.isConnecting}
                        isWorking={isWorking}
                        messages={messages}
                        onAnswer={(requestId, decision) => void chat.answerRequest(requestId, decision)}
                        onDownload={chat.downloadFile}
                    >
                        {chat.isLoading && !agent && (
                            <p className="text-sm text-muted-foreground">The chat is loading.</p>
                        )}

                        {isEmpty && (
                            <div className="m-auto flex w-full flex-col items-center gap-3 text-center">
                                {!agent.remembers && (
                                    <p className="text-sm text-muted-foreground">
                                        This agent does not remember earlier messages.
                                    </p>
                                )}

                                {suggestions.map((suggestion) => (
                                    <Button
                                        className="h-auto max-w-full py-1.5 text-left whitespace-normal"
                                        key={suggestion}
                                        onClick={() => {
                                            setText(suggestion);

                                            paneRef.current?.querySelector('textarea')?.focus();
                                        }}
                                        size="sm"
                                        type="button"
                                        variant="outline"
                                    >
                                        {suggestion}
                                    </Button>
                                ))}
                            </div>
                        )}

                        {error && (
                            <div className="flex flex-wrap items-center gap-2 text-sm">
                                <p className="text-destructive" role="alert">
                                    {error}
                                </p>

                                {needsSignIn && (
                                    <Button asChild size="sm" variant="outline">
                                        <a href={getSignInAddress()} onClick={() => keepText(agentKey, text)}>
                                            Sign in
                                        </a>
                                    </Button>
                                )}

                                {!agent && !needsSignIn && (
                                    <Button onClick={chat.reload} size="sm" type="button" variant="outline">
                                        Try again
                                    </Button>
                                )}
                            </div>
                        )}
                    </ChatThread>

                    <ChatBox
                        fileError={chat.fileError}
                        files={chat.files}
                        isDisabled={!agent || isSending || needsSignIn}
                        isSending={isSending}
                        isWaiting={isWaiting}
                        isWorking={isWorking}
                        onAddFiles={chat.addFiles}
                        onChange={setText}
                        onRemoveFile={chat.removeFile}
                        onSend={() => void send()}
                        onStop={chat.stop}
                        takesFiles={agent?.fileLimits !== undefined}
                        text={text}
                    />
                </>
            )}

            <p className="sr-only" role="status">
                {openRequest && getOpenRequestText(openRequest)}

                {isAnswered && !isWorking && lastMessage && (getEndText(lastMessage) ?? 'The answer is finished.')}
            </p>
        </section>
    );
}

function getOpenRequestText(request: ChatRequestI) {
    return request.decider === 'PERSON' ? 'The agent needs your answer.' : getRequestNote(request);
}

function getSignInAddress() {
    const {hash, pathname, search} = window.location;

    return `/auth/login?returnTo=${encodeURIComponent(pathname + search + hash)}`;
}

function getTextKey(agentKey: string) {
    return `bytechef-chat-text:${agentKey}`;
}

function keepText(agentKey: string, text: string) {
    try {
        window.sessionStorage.setItem(getTextKey(agentKey), text);
    } catch {
        return;
    }
}

function readKeptText(agentKey: string) {
    try {
        return window.sessionStorage.getItem(getTextKey(agentKey)) ?? '';
    } catch {
        return '';
    }
}
