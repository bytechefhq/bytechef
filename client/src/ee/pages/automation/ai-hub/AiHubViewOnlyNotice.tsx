import {type AiHubChatUserI} from '@/ee/pages/automation/ai-hub/chats/aiHubChat';

interface AiHubViewOnlyNoticeProps {
    owner?: AiHubChatUserI | null;
}

const AiHubViewOnlyNotice = ({owner}: AiHubViewOnlyNoticeProps) => (
    <div className="mx-auto w-full max-w-[var(--thread-max-width,44.5rem)] px-3 pb-2">
        <p
            className="rounded-2xl border border-border bg-muted/40 px-4 py-3 text-center text-sm text-muted-foreground"
            role="note"
        >
            {`You can view this chat but not send messages. To take part, ask ${owner?.displayName ?? 'the owner'}.`}
        </p>
    </div>
);

export default AiHubViewOnlyNotice;
