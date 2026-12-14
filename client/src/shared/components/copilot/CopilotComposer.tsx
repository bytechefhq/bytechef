import LoadingDots from '@/components/LoadingDots';
import {type CopilotSuggestionType} from '@/shared/components/copilot/copilotSuggestions';
import useCopilotComposer from '@/shared/components/copilot/hooks/useCopilotComposer';
import {ContextType} from '@/shared/components/copilot/stores/useCopilotStore';
import {Suspense, lazy} from 'react';
import {twMerge} from 'tailwind-merge';

const CopilotPanelContent = lazy(() =>
    import('@/shared/components/copilot/CopilotPanelImpl').then((module) => ({default: module.CopilotPanelContent}))
);

const LoadingState = () => (
    <div className="flex size-full items-center justify-center p-4">
        <LoadingDots />
    </div>
);

interface CopilotComposerProps {
    composerPlaceholder: string;
    context: ContextType;
    hidePanelHeader?: boolean;
    onClose: () => void;
    panelClassName?: string;
    suggestions: CopilotSuggestionType[];
}

const CopilotComposer = ({
    composerPlaceholder,
    context,
    hidePanelHeader,
    onClose,
    panelClassName,
    suggestions,
}: CopilotComposerProps) => {
    const {conversationReady} = useCopilotComposer({composerPlaceholder, context});

    if (!conversationReady) {
        return <LoadingState />;
    }

    return (
        <Suspense fallback={<LoadingState />}>
            <CopilotPanelContent
                className={twMerge(
                    'h-full w-full max-w-4xl overflow-hidden rounded-md border border-stroke-neutral-secondary',
                    panelClassName
                )}
                hideHeader={hidePanelHeader}
                onClose={onClose}
                source={context.source}
                suggestions={suggestions}
            />
        </Suspense>
    );
};

export default CopilotComposer;
