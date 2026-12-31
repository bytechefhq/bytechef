import {ArrowLeftIcon, Trash2Icon} from 'lucide-react';
import {useContext, useLayoutEffect, useRef, useState} from 'react';

import {WORKING_TEXT} from '../../shared/chat/chatTexts';
import {ChatButton} from './ChatButton';
import {EarlyInputGuardContext} from './earlyInputGuardContext';

import type {ChatSummaryI} from '../../shared/chat/chatTypes';

interface ChatListProps {
    conversationId?: string;
    conversations?: ChatSummaryI[];
    error?: string;
    isLoading: boolean;
    isSending: boolean;
    isWorking: boolean;
    onBack: () => void;
    onDelete: (id: string) => Promise<boolean>;
    onOpen: (id: string) => void;
    onReload: () => void;
}

const BUSY_TEXT = 'Wait until the answer is finished, or stop it, to open another chat.';
const DELETE_TEXT = "Delete this chat? The project's executions keep its messages until they are deleted too.";

const DATE_FORMAT = new Intl.DateTimeFormat(undefined, {dateStyle: 'medium', timeStyle: 'short'});

export const ChatList = ({
    conversationId,
    conversations,
    error,
    isLoading,
    isSending,
    isWorking,
    onBack,
    onDelete,
    onOpen,
    onReload,
}: ChatListProps) => {
    const [askedId, setAskedId] = useState<string | undefined>(undefined);
    const [deletedId, setDeletedId] = useState<string | undefined>(undefined);

    const focusNameRef = useRef<string | undefined>('back');
    const listRef = useRef<HTMLDivElement>(null);

    const restartGuard = useContext(EarlyInputGuardContext)?.restart;

    const isBusy = isSending || isWorking;

    const ask = (id: string) => {
        focusNameRef.current = 'cancel';

        setAskedId(id);
    };

    const cancel = (id: string) => {
        focusNameRef.current = `delete-${id}`;

        setAskedId(undefined);
    };

    const deleteChat = async (id: string) => {
        const index = conversations?.findIndex((conversation) => conversation.id === id) ?? -1;
        const nextConversation = conversations?.[index + 1] ?? conversations?.[index - 1];

        setDeletedId(id);

        const isDeleted = await onDelete(id);

        focusNameRef.current = isDeleted && nextConversation ? `delete-${nextConversation.id}` : 'back';

        setDeletedId(undefined);
        setAskedId(undefined);
    };

    useLayoutEffect(() => {
        restartGuard?.();

        const name = focusNameRef.current;

        focusNameRef.current = undefined;

        if (name) {
            listRef.current?.querySelector<HTMLElement>(`[data-focus-name="${name}"]`)?.focus();
        }
    }, [askedId, conversations, restartGuard]);

    return (
        <div className="flex min-h-0 flex-1 flex-col" ref={listRef}>
            <div className="flex shrink-0 items-center gap-2 px-2 pt-2">
                <ChatButton
                    data-focus-name="back"
                    icon={<ArrowLeftIcon />}
                    label="Back"
                    onClick={onBack}
                    size="sm"
                    variant="ghost"
                />

                <h3 className="text-sm font-semibold">Earlier chats</h3>
            </div>

            <div className="mx-auto flex min-h-0 w-full max-w-3xl flex-1 flex-col gap-2 overflow-y-auto p-4 text-sm">
                {isLoading && !conversations && <p className="text-content-neutral-secondary">The list is loading.</p>}

                {error && (
                    <div className="flex flex-wrap items-center gap-2">
                        <p className="text-content-destructive-primary" role="alert">
                            {error}
                        </p>

                        {!conversations && (
                            <ChatButton label="Try again" onClick={onReload} size="sm" variant="outline" />
                        )}
                    </div>
                )}

                {conversations?.length === 0 && <p className="text-content-neutral-secondary">No earlier chats</p>}

                {isBusy && conversations && conversations.length > 0 && (
                    <p className="text-content-neutral-secondary">{BUSY_TEXT}</p>
                )}

                <ul className="flex flex-col gap-1">
                    {conversations?.map(({id, isRunning, lastMessageDate, title}) => {
                        const isCurrent = id === conversationId;
                        const name = title || 'Chat without a title';

                        const details = [
                            DATE_FORMAT.format(new Date(lastMessageDate)),
                            isCurrent && 'Shown now',
                            isRunning && WORKING_TEXT,
                        ].filter(Boolean);

                        return (
                            <li className="rounded-md border border-stroke-neutral-secondary p-1" key={id}>
                                <div className="flex items-center gap-1">
                                    <ChatButton
                                        aria-current={isCurrent || undefined}
                                        className="h-auto min-w-0 flex-1 flex-col items-start gap-0.5 px-2 py-1.5 text-left"
                                        disabled={(isBusy && !isCurrent) || deletedId !== undefined}
                                        onClick={() => onOpen(id)}
                                        size="sm"
                                        variant="ghost"
                                    >
                                        <span className="w-full truncate text-sm">{name}</span>

                                        <span className="w-full truncate font-normal text-content-neutral-secondary">
                                            {details.join(', ')}
                                        </span>
                                    </ChatButton>

                                    <ChatButton
                                        aria-label={`Delete ${name}`}
                                        data-focus-name={`delete-${id}`}
                                        disabled={(isCurrent && isSending) || deletedId !== undefined}
                                        icon={<Trash2Icon />}
                                        onClick={() => ask(id)}
                                        size="iconSm"
                                        variant="ghost"
                                    />
                                </div>

                                {askedId === id && (
                                    <div className="flex flex-col gap-2 px-2 py-1.5">
                                        <p>{DELETE_TEXT}</p>

                                        <div className="flex gap-2">
                                            <ChatButton
                                                disabled={deletedId !== undefined}
                                                label="Delete"
                                                onClick={() => void deleteChat(id)}
                                                size="sm"
                                                variant="destructive"
                                            />

                                            <ChatButton
                                                data-focus-name="cancel"
                                                disabled={deletedId !== undefined}
                                                label="Cancel"
                                                onClick={() => cancel(id)}
                                                size="sm"
                                                variant="outline"
                                            />
                                        </div>
                                    </div>
                                )}
                            </li>
                        );
                    })}
                </ul>
            </div>
        </div>
    );
};
