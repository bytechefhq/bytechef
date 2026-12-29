import {TooltipIconButton} from '@/components/assistant-ui/tooltip-icon-button';
import {isWebhookBridgedChat} from '@/ee/pages/automation/ai-hub/chats/aiHubChat';
import {useAiHubChatAccess} from '@/ee/pages/automation/ai-hub/chats/aiHubChatAccess';
import useCurrentAiHubChat from '@/ee/pages/automation/ai-hub/chats/hooks/useCurrentAiHubChat';
import {
    canReplaceTurn,
    getMessageAuthor,
    hasSeveralAuthors,
    isOwnMessage,
} from '@/ee/pages/automation/ai-hub/chats/messageAuthor';
import AiHubMessageContent from '@/ee/pages/automation/ai-hub/messages/AiHubMessageContent';
import AiHubMessageResources from '@/ee/pages/automation/ai-hub/messages/AiHubMessageResources';
import AiChatFeedbackButtons from '@/shared/components/ai-chat/messages/AiChatFeedbackButtons';
import {useAuthenticationStore} from '@/shared/stores/useAuthenticationStore';
import {ActionBarPrimitive, ComposerPrimitive, MessagePrimitive, useAuiState} from '@assistant-ui/react';
import {format, isToday} from 'date-fns';
import {CheckIcon, CopyIcon, DownloadIcon, PencilIcon, RefreshCwIcon} from 'lucide-react';
import {FC} from 'react';

const TOOL_APPROVAL_STATUS_PREFIX = '[tool-approval #';

const useCanReplaceTurn = (): boolean => {
    const currentUserId = useAuthenticationStore((state) => state.account?.id);

    const access = useAiHubChatAccess();

    return useAuiState((state) =>
        canReplaceTurn({
            access,
            currentUserId,
            messageIndex: state.message.index,
            messages: state.thread.messages,
        })
    );
};

const AiHubMessageAuthor: FC = () => {
    const currentUserId = useAuthenticationStore((state) => state.account?.id);

    const authorName = useAuiState((state) =>
        isOwnMessage(state.message, currentUserId) || !hasSeveralAuthors(state.thread.messages, currentUserId)
            ? undefined
            : getMessageAuthor(state.message)?.displayName
    );

    if (!authorName) {
        return null;
    }

    return (
        <span className="px-1 text-xs text-muted-foreground" data-testid="message-author">
            {authorName}
        </span>
    );
};

const AiHubEditComposer: FC = () => (
    <div className="aui-cc-edit-composer-wrapper mx-auto flex w-full max-w-[var(--thread-max-width)] flex-col gap-4 px-2 first:mt-4">
        <ComposerPrimitive.Root className="aui-cc-edit-composer-root ml-auto flex w-full max-w-[87.5%] flex-col rounded-xl bg-muted">
            <ComposerPrimitive.Input
                autoFocus
                className="aui-cc-edit-composer-input flex min-h-[60px] w-full resize-none border-0 bg-transparent p-4 text-foreground ring-0 outline-none"
            />

            <div className="flex justify-end gap-2 p-2">
                <ComposerPrimitive.Cancel asChild>
                    <button className="rounded-md border border-input px-3 py-1 text-xs hover:bg-accent" type="button">
                        Cancel
                    </button>
                </ComposerPrimitive.Cancel>

                <ComposerPrimitive.Send asChild>
                    <button
                        className="rounded-md bg-primary px-3 py-1 text-xs text-primary-foreground hover:opacity-90"
                        type="button"
                    >
                        Save and resend
                    </button>
                </ComposerPrimitive.Send>
            </div>
        </ComposerPrimitive.Root>
    </div>
);

const AiHubCopyButton: FC = () => (
    <ActionBarPrimitive.Copy asChild>
        <TooltipIconButton tooltip="Copy">
            <MessagePrimitive.If copied>
                <CheckIcon />
            </MessagePrimitive.If>

            <MessagePrimitive.If copied={false}>
                <CopyIcon />
            </MessagePrimitive.If>
        </TooltipIconButton>
    </ActionBarPrimitive.Copy>
);

const AiHubMessageTimestamp: FC = () => {
    const createdAt = useAuiState((state) => state.message.createdAt);

    return (
        <time
            className="px-1 text-xs whitespace-nowrap"
            dateTime={createdAt.toISOString()}
            title={format(createdAt, 'PPpp')}
        >
            {format(createdAt, isToday(createdAt) ? 'p' : 'MMM d, p')}
        </time>
    );
};

const AiHubUserActionBar: FC = () => {
    const canEdit = useCanReplaceTurn();

    return (
        <ActionBarPrimitive.Root
            autohide="not-last"
            className="aui-cc-user-action-bar flex items-center justify-end gap-1 text-muted-foreground"
            hideWhenRunning
        >
            <AiHubMessageTimestamp />

            {canEdit && (
                <ActionBarPrimitive.Edit asChild>
                    <TooltipIconButton className="aui-cc-user-action-edit" tooltip="Edit">
                        <PencilIcon />
                    </TooltipIconButton>
                </ActionBarPrimitive.Edit>
            )}

            <AiHubCopyButton />
        </ActionBarPrimitive.Root>
    );
};

const AiHubAssistantActionBar: FC = () => {
    const {canParticipate} = useAiHubChatAccess();
    const canRefresh = useCanReplaceTurn();
    const currentChat = useCurrentAiHubChat();

    return (
        <ActionBarPrimitive.Root
            autohide="not-last"
            className="aui-cc-assistant-action-bar flex items-center gap-1 text-muted-foreground"
            hideWhenRunning
        >
            <AiHubCopyButton />

            <ActionBarPrimitive.ExportMarkdown asChild>
                <TooltipIconButton tooltip="Download as Markdown">
                    <DownloadIcon />
                </TooltipIconButton>
            </ActionBarPrimitive.ExportMarkdown>

            {canRefresh && (
                <ActionBarPrimitive.Reload asChild>
                    <TooltipIconButton tooltip="Refresh">
                        <RefreshCwIcon />
                    </TooltipIconButton>
                </ActionBarPrimitive.Reload>
            )}

            <AiChatFeedbackButtons reportable={canParticipate && !isWebhookBridgedChat(currentChat?.kind)} />

            <AiHubMessageTimestamp />
        </ActionBarPrimitive.Root>
    );
};

const AiHubUserMessage: FC = () => {
    const content = useAuiState((state) => state.message.content);

    const firstTextPart = content.find((part) => part.type === 'text');
    const firstTextValue = firstTextPart && 'text' in firstTextPart ? firstTextPart.text : undefined;

    if (firstTextValue?.startsWith(TOOL_APPROVAL_STATUS_PREFIX)) {
        const closingBracketIndex = firstTextValue.indexOf(']');
        const statusLine =
            closingBracketIndex >= 0 ? firstTextValue.slice(1, closingBracketIndex) : firstTextValue.slice(1);

        return (
            <div
                className="mx-auto w-full max-w-[var(--thread-max-width)] px-3 py-1 text-xs text-muted-foreground"
                data-testid="tool-approval-status-line"
            >
                {statusLine}
            </div>
        );
    }

    return (
        <MessagePrimitive.Root asChild>
            <div
                className="aui-cc-user-message mx-auto grid w-full max-w-[var(--thread-max-width)] auto-rows-auto grid-cols-[minmax(72px,1fr)_auto] gap-y-2 px-3 py-3 first:mt-3 last:mb-2 [&:where(>*)]:col-start-2"
                data-role="user"
            >
                <div className="col-start-2 flex min-w-0 flex-col items-end gap-1">
                    <AiHubMessageAuthor />

                    <AiHubMessageResources />

                    <div className="rounded-2xl bg-muted px-4 py-2 text-sm break-words text-foreground">
                        <AiHubMessageContent />
                    </div>

                    <div className="min-h-6">
                        <AiHubUserActionBar />
                    </div>
                </div>
            </div>
        </MessagePrimitive.Root>
    );
};

const AiHubAssistantMessage: FC = () => {
    const continuedByAssistant = useAuiState(
        (state) => state.thread.messages[state.message.index + 1]?.role === 'assistant'
    );

    return (
        <MessagePrimitive.Root asChild>
            <div
                className="aui-cc-assistant-message relative mx-auto w-full max-w-[var(--thread-max-width)] py-3 last:mb-12"
                data-role="assistant"
            >
                <div className="mx-3 text-sm leading-7 break-words text-foreground">
                    <AiHubMessageContent />
                </div>

                {!continuedByAssistant && (
                    <div className="mx-2 mt-2 -mb-3 min-h-6">
                        <AiHubAssistantActionBar />
                    </div>
                )}
            </div>
        </MessagePrimitive.Root>
    );
};

export const AiHubMessageComponents = {
    AssistantMessage: AiHubAssistantMessage,
    EditComposer: AiHubEditComposer,
    UserMessage: AiHubUserMessage,
};

export default AiHubAssistantMessage;
