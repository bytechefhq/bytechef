import LoadingDots from '@/components/LoadingDots';
import useAiSkillComposer from '@/pages/automation/ai/skills/hooks/useAiSkillComposer';
import {type CopilotSuggestionType} from '@/shared/components/copilot/copilotSuggestions';
import {Source} from '@/shared/components/copilot/stores/useCopilotStore';
import {Suspense, lazy} from 'react';
import {twMerge} from 'tailwind-merge';

const CopilotPanelContent = lazy(() =>
    import('@/shared/components/copilot/CopilotPanelImpl').then((module) => ({default: module.CopilotPanelContent}))
);

const SKILL_COMPOSER_SUGGESTIONS: CopilotSuggestionType[] = [
    {
        label: 'into a short status update',
        prompt: 'Create a skill that summarizes a support ticket thread into a short status update with next steps.',
        title: 'Summarize support tickets',
    },
    {
        label: 'against our style guide',
        prompt: 'Create a skill that reviews a pull request description against our engineering style guide.',
        title: 'Review pull requests',
    },
    {
        label: 'from a list of merged changes',
        prompt: 'Create a skill that drafts customer-facing release notes from a list of merged changes.',
        title: 'Draft release notes',
    },
];

const LoadingState = () => (
    <div className="flex size-full items-center justify-center p-4">
        <LoadingDots />
    </div>
);

interface AiSkillComposerProps {
    hidePanelHeader?: boolean;
    panelClassName?: string;
}

const AiSkillComposer = ({hidePanelHeader, panelClassName}: AiSkillComposerProps = {}) => {
    const {conversationReady, handleClose} = useAiSkillComposer();

    return (
        <div className="flex min-h-0 flex-1 justify-center" data-testid="ai-skill-composer">
            {conversationReady ? (
                <Suspense fallback={<LoadingState />}>
                    <CopilotPanelContent
                        className={twMerge(
                            'h-full w-full max-w-4xl overflow-hidden rounded-md border border-stroke-neutral-secondary',
                            panelClassName
                        )}
                        hideHeader={hidePanelHeader}
                        onClose={handleClose}
                        source={Source.SKILLS}
                        suggestions={SKILL_COMPOSER_SUGGESTIONS}
                    />
                </Suspense>
            ) : (
                <LoadingState />
            )}
        </div>
    );
};

export default AiSkillComposer;
