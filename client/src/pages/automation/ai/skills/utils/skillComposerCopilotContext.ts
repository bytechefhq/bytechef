import {ContextType, IntentCopilotParametersI, MODE, Source} from '@/shared/components/copilot/stores/useCopilotStore';

export const SKILL_COMPOSER_INTENT = 'createSkill';

export const SKILL_COMPOSER_COPILOT_CONTEXT: ContextType = {
    mode: MODE.BUILD,
    parameters: {intent: SKILL_COMPOSER_INTENT},
    source: Source.SKILLS,
};

export const isSkillComposerCopilotContext = (context: ContextType | undefined): boolean =>
    context?.source === Source.SKILLS &&
    (context.parameters as Partial<IntentCopilotParametersI> | undefined)?.intent === SKILL_COMPOSER_INTENT;
