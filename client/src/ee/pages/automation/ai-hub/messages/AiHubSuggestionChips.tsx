import {Button} from '@/components/ui/button';
import {useAiHubComposerStore} from '@/ee/pages/automation/ai-hub/composer/stores/useAiHubComposerStore';
import {SuggestionPrimitive, ThreadPrimitive} from '@assistant-ui/react';
import {FC} from 'react';
import {twMerge} from 'tailwind-merge';

interface AiHubSuggestionChipsProps {
    className?: string;
}

const AiHubSuggestionChips: FC<AiHubSuggestionChipsProps> = ({className}) => {
    const attachmentUploading = useAiHubComposerStore((state) => state.attachmentUploading);

    return (
        <div className={twMerge('flex w-full flex-wrap items-center justify-center gap-2 px-4', className)}>
            <ThreadPrimitive.Suggestions>
                {({suggestion}) => (
                    <div className="max-w-full min-w-0 animate-in duration-200 fill-mode-both fade-in slide-in-from-bottom-2">
                        <SuggestionPrimitive.Trigger asChild send>
                            <Button
                                className="h-auto max-w-full overflow-hidden rounded-full border border-border/60 px-3.5 py-1.5 text-sm font-normal text-ellipsis whitespace-nowrap text-foreground transition-colors hover:bg-muted"
                                disabled={attachmentUploading}
                                title={suggestion.prompt}
                                variant="ghost"
                            >
                                <span className="min-w-0 truncate">{suggestion.title || suggestion.prompt}</span>
                            </Button>
                        </SuggestionPrimitive.Trigger>
                    </div>
                )}
            </ThreadPrimitive.Suggestions>
        </div>
    );
};

export default AiHubSuggestionChips;
