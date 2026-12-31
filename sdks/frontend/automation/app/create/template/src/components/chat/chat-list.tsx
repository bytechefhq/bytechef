import type {ChatSummaryI} from '@bytechef/app/chat';
import {ArrowLeftIcon, Trash2Icon} from 'lucide-react';
import {useLayoutEffect, useRef, useState} from 'react';

import {Button} from '@/components/ui/button';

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

export function ChatList({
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
}: ChatListProps) {
    const [askedId, setAskedId] = useState<string | undefined>(undefined);
    const [deletedId, setDeletedId] = useState<string | undefined>(undefined);

    const focusNameRef = useRef<string | undefined>('back');
    const listRef = useRef<HTMLDivElement>(null);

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
        const name = focusNameRef.current;

        focusNameRef.current = undefined;

        if (name) {
            listRef.current?.querySelector<HTMLElement>(`[data-focus-name="${name}"]`)?.focus();
        }
    }, [askedId, conversations]);

    return (
        <div className="flex min-h-0 flex-1 flex-col" ref={listRef}>
            <div className="flex shrink-0 items-center gap-2 px-2 pt-2">
                <Button data-focus-name="back" onClick={onBack} size="sm" variant="ghost" type="button">
                    <ArrowLeftIcon aria-hidden />
                    Back
                </Button>

                <h3 className="text-sm font-semibold">Earlier chats</h3>
            </div>

            <div className="mx-auto flex min-h-0 w-full max-w-3xl flex-1 flex-col gap-2 overflow-y-auto p-4 text-sm">
                {isLoading && !conversations && <p className="text-muted-foreground">The list is loading.</p>}

                {error && (
                    <div className="flex flex-wrap items-center gap-2">
                        <p className="text-destructive" role="alert">
                            {error}
                        </p>

                        {!conversations && (
                            <Button onClick={onReload} size="sm" variant="outline" type="button">
                                Try again
                            </Button>
                        )}
                    </div>
                )}

                {conversations?.length === 0 && <p className="text-muted-foreground">No earlier chats</p>}

                {isBusy && conversations && conversations.length > 0 && (
                    <p className="text-muted-foreground">{BUSY_TEXT}</p>
                )}

                <ul className="flex flex-col gap-1">
                    {conversations?.map(({id, isRunning, lastMessageDate, title}) => {
                        const isCurrent = id === conversationId;
                        const name = title || 'Chat without a title';

                        const details = [
                            DATE_FORMAT.format(new Date(lastMessageDate)),
                            isCurrent && 'Shown now',
                            isRunning && 'Working',
                        ].filter(Boolean);

                        return (
                            <li className="rounded-md border p-1" key={id}>
                                <div className="flex items-center gap-1">
                                    <Button
                                        type="button"
                                        aria-current={isCurrent || undefined}
                                        className="h-auto min-w-0 flex-1 flex-col items-start gap-0.5 px-2 py-1.5 text-left"
                                        disabled={(isBusy && !isCurrent) || deletedId !== undefined}
                                        onClick={() => onOpen(id)}
                                        size="sm"
                                        variant="ghost"
                                    >
                                        <span className="w-full truncate text-sm">{name}</span>

                                        <span className="w-full truncate font-normal text-muted-foreground">
                                            {details.join(', ')}
                                        </span>
                                    </Button>

                                    <Button
                                        aria-label={`Delete ${name}`}
                                        data-focus-name={`delete-${id}`}
                                        disabled={(isCurrent && isSending) || deletedId !== undefined}
                                        onClick={() => ask(id)}
                                        size="icon-sm"
                                        variant="ghost"
                                        type="button"
                                    >
                                        <Trash2Icon aria-hidden />
                                    </Button>
                                </div>

                                {askedId === id && (
                                    <div className="flex flex-col gap-2 px-2 py-1.5">
                                        <p>{DELETE_TEXT}</p>

                                        <div className="flex gap-2">
                                            <Button
                                                disabled={deletedId !== undefined}
                                                onClick={() => void deleteChat(id)}
                                                size="sm"
                                                variant="destructive"
                                                type="button"
                                            >
                                                Delete
                                            </Button>

                                            <Button
                                                data-focus-name="cancel"
                                                disabled={deletedId !== undefined}
                                                onClick={() => cancel(id)}
                                                size="sm"
                                                variant="outline"
                                                type="button"
                                            >
                                                Cancel
                                            </Button>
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
}
