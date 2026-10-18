const AiHubChatLoading = () => (
    <div className="flex size-full items-center justify-center p-8" data-testid="ai-hub-chat-loading">
        <div className="flex animate-pulse space-x-2">
            <div className="size-4 rounded-full bg-content-neutral-tertiary"></div>

            <div className="size-4 rounded-full bg-content-neutral-tertiary"></div>

            <div className="size-4 rounded-full bg-content-neutral-tertiary"></div>

            <div className="size-4 rounded-full bg-content-neutral-tertiary"></div>
        </div>
    </div>
);

export default AiHubChatLoading;
