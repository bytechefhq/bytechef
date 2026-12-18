import {useAiSkillsStore} from '@/pages/automation/ai/skills/stores/useAiSkillsStore';
import useCopilotPostTurnRegistry from '@/shared/components/copilot/stores/useCopilotPostTurnRegistry';
import {Source} from '@/shared/components/copilot/stores/useCopilotStore';
import {AI_SKILLS_SETTINGS_PATH} from '@/shared/navigation/settingsPaths';
import {useCallback, useEffect} from 'react';
import {useNavigate} from 'react-router-dom';

export default function useAiSkillComposer() {
    const navigate = useNavigate();

    const handleClose = useCallback(() => navigate(AI_SKILLS_SETTINGS_PATH), [navigate]);

    useEffect(() => {
        return () => {
            useAiSkillsStore.getState().setComposerCreatedSkillId(null);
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

    return {handleClose};
}
