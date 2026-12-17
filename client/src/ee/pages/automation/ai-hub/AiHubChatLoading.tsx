import {Skeleton} from '@/components/ui/skeleton';
import {twMerge} from 'tailwind-merge';

const MESSAGE_PLACEHOLDERS = [
    {id: 'first-user-message', lineWidths: ['w-56'], user: true},
    {id: 'first-assistant-message', lineWidths: ['w-full', 'w-11/12', 'w-2/3'], user: false},
    {id: 'second-user-message', lineWidths: ['w-72'], user: true},
    {id: 'second-assistant-message', lineWidths: ['w-full', 'w-4/5'], user: false},
];

const AiHubChatLoading = () => (
    <div className="flex size-full justify-center overflow-hidden p-8" data-testid="ai-hub-chat-loading">
        <div className="flex w-full max-w-[var(--thread-max-width,44.5rem)] flex-col gap-8">
            {MESSAGE_PLACEHOLDERS.map((messagePlaceholder) => (
                <div
                    className={twMerge('flex flex-col gap-2', messagePlaceholder.user ? 'items-end' : 'items-start')}
                    key={messagePlaceholder.id}
                >
                    {messagePlaceholder.user ? (
                        <Skeleton className={twMerge('h-10 rounded-2xl', messagePlaceholder.lineWidths[0])} />
                    ) : (
                        messagePlaceholder.lineWidths.map((lineWidth) => (
                            <Skeleton className={twMerge('h-4', lineWidth)} key={lineWidth} />
                        ))
                    )}
                </div>
            ))}
        </div>
    </div>
);

export default AiHubChatLoading;
