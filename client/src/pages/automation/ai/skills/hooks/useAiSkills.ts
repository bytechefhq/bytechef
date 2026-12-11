import {useAiSkillsStore} from '@/pages/automation/ai/skills/stores/useAiSkillsStore';
import invalidateSkillQueries from '@/pages/automation/ai/skills/utils/invalidateSkillQueries';
import {parseJson} from '@/shared/components/ai-chat/messages/toToolResultDataPart';
import useCopilotPostTurnRegistry from '@/shared/components/copilot/stores/useCopilotPostTurnRegistry';
import useCopilotStateContributorRegistry from '@/shared/components/copilot/stores/useCopilotStateContributorRegistry';
import {Source, useCopilotStore} from '@/shared/components/copilot/stores/useCopilotStore';
import useCopilotToolResultHandlerRegistry from '@/shared/components/copilot/stores/useCopilotToolResultHandlerRegistry';
import {AI_SKILLS_SETTINGS_PATH} from '@/shared/navigation/settingsPaths';
import {useQueryClient} from '@tanstack/react-query';
import {useCallback, useEffect} from 'react';
import {useNavigate, useParams} from 'react-router-dom';

type AiSkillsRouteType = 'detail' | 'list';

interface CreatedAiSkillI {
    id?: number | string;
}

const determineRoute = (skillId: string | undefined): AiSkillsRouteType => {
    return skillId ? 'detail' : 'list';
};

export default function useAiSkills() {
    const closeSkillDetail = useAiSkillsStore((state) => state.closeSkillDetail);
    const openSkillDetail = useAiSkillsStore((state) => state.openSkillDetail);
    const selectedSkillId = useAiSkillsStore((state) => state.selectedSkillId);
    const skillsHeaderInfo = useAiSkillsStore((state) => state.skillsHeaderInfo);
    const skillsView = useAiSkillsStore((state) => state.skillsView);

    const registerPostTurn = useCopilotPostTurnRegistry((state) => state.register);

    const {skillId} = useParams<{skillId?: string}>();

    const navigate = useNavigate();

    const queryClient = useQueryClient();

    const route = determineRoute(skillId);

    const isDetailView = route === 'detail';

    const headerTitle = isDetailView ? (skillsHeaderInfo.title ?? 'Skill') : 'AI Skills';

    const showToolbar = route === 'list';
    const showSearchAndCreate = skillsView !== 'empty';

    const handleBack = useCallback(() => navigate(AI_SKILLS_SETTINGS_PATH), [navigate]);

    useEffect(() => {
        return registerPostTurn(Source.SKILLS, () => {
            invalidateSkillQueries(queryClient);
        });
    }, [queryClient, registerPostTurn]);

    useEffect(() => {
        return useCopilotToolResultHandlerRegistry.getState().register('createAiSkill', (content) => {
            const createdSkill = parseJson<CreatedAiSkillI>(content, 'createAiSkill result');
            const createdSkillId = createdSkill?.id;

            if (createdSkillId == null || useCopilotStore.getState().context.source !== Source.SKILLS) {
                return;
            }

            useCopilotStore.getState().setKeepConversationOnNavigation(true);

            void navigate(`${AI_SKILLS_SETTINGS_PATH}/${createdSkillId}`);
        });
    }, [navigate]);

    useEffect(() => {
        return useCopilotStateContributorRegistry.getState().register(() => {
            const {selectedSkillId: activeSkillId, skillsHeaderInfo: activeHeaderInfo} = useAiSkillsStore.getState();

            if (activeSkillId == null) {
                return {};
            }

            return {
                currentSelectedSkillId: activeSkillId,
                currentSelectedSkillName: activeHeaderInfo.title,
            };
        });
    }, []);

    useEffect(() => {
        if (route === 'detail' && skillId && selectedSkillId !== skillId) {
            openSkillDetail(skillId, '');
        } else if (route === 'list' && skillsView === 'detail') {
            closeSkillDetail();
        }
    }, [closeSkillDetail, openSkillDetail, route, selectedSkillId, skillId, skillsView]);

    return {
        handleBack,
        headerTitle,
        isDetailView,
        showSearchAndCreate,
        showToolbar,
    };
}
