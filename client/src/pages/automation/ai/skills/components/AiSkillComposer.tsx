import useAiSkillComposer from '@/pages/automation/ai/skills/hooks/useAiSkillComposer';
import {SKILL_COMPOSER_COPILOT_CONTEXT} from '@/pages/automation/ai/skills/utils/skillComposerCopilotContext';
import CopilotComposer from '@/shared/components/copilot/CopilotComposer';
import {type CopilotSuggestionType} from '@/shared/components/copilot/copilotSuggestions';

const SKILL_COMPOSER_PLACEHOLDER = 'Describe the skill you want to create...';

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

interface AiSkillComposerProps {
    hidePanelHeader?: boolean;
    panelClassName?: string;
}

const AiSkillComposer = ({hidePanelHeader, panelClassName}: AiSkillComposerProps = {}) => {
    const {handleClose} = useAiSkillComposer();

    return (
        <div className="flex min-h-0 flex-1 justify-center" data-testid="ai-skill-composer">
            <CopilotComposer
                composerPlaceholder={SKILL_COMPOSER_PLACEHOLDER}
                context={SKILL_COMPOSER_COPILOT_CONTEXT}
                hidePanelHeader={hidePanelHeader}
                onClose={handleClose}
                panelClassName={panelClassName}
                suggestions={SKILL_COMPOSER_SUGGESTIONS}
            />
        </div>
    );
};

export default AiSkillComposer;
