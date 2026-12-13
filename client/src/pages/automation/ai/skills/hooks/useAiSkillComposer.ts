import {useAiSkillsStore} from '@/pages/automation/ai/skills/stores/useAiSkillsStore';
import {SKILL_COMPOSER_COPILOT_CONTEXT} from '@/pages/automation/ai/skills/utils/skillComposerCopilotContext';
import useCopilotPostTurnRegistry from '@/shared/components/copilot/stores/useCopilotPostTurnRegistry';
import {Source, useCopilotStore} from '@/shared/components/copilot/stores/useCopilotStore';
import {AI_SKILLS_SETTINGS_PATH} from '@/shared/navigation/settingsPaths';
import {useCallback, useEffect, useState} from 'react';
import {useNavigate} from 'react-router-dom';

const SKILL_COMPOSER_PLACEHOLDER = 'Describe the skill you want to create...';

export default function useAiSkillComposer() {
    const [conversationReady, setConversationReady] = useState(false);

    const navigate = useNavigate();

    const handleClose = useCallback(() => navigate(AI_SKILLS_SETTINGS_PATH), [navigate]);

    useEffect(() => {
        let conversationToken: string | null = null;

        const timeoutId = setTimeout(() => {
            const {generateConversationId, resetMessages, saveConversationState, setComposerPlaceholder, setContext} =
                useCopilotStore.getState();

            conversationToken = saveConversationState();

            resetMessages();
            generateConversationId();
            setContext(SKILL_COMPOSER_COPILOT_CONTEXT);
            setComposerPlaceholder(SKILL_COMPOSER_PLACEHOLDER);

            setConversationReady(true);
        }, 0);

        return () => {
            clearTimeout(timeoutId);

            useAiSkillsStore.getState().setComposerCreatedSkillId(null);

            if (conversationToken !== null) {
                useCopilotStore.getState().restoreConversationState(conversationToken);
            }
        };
    }, []);

    useEffect(() => {
        return useCopilotPostTurnRegistry.getState().register(Source.SKILLS, () => {
            const {composerCreatedSkillId, setComposerCreatedSkillId} = useAiSkillsStore.getState();

            if (composerCreatedSkillId == null) {
                return;
            }

            setComposerCreatedSkillId(null);

            void navigate(`${AI_SKILLS_SETTINGS_PATH}/${composerCreatedSkillId}`);
        });
    }, [navigate]);

    return {conversationReady, handleClose};
}
