import {useAiSkillsStore} from '@/pages/automation/ai/skills/stores/useAiSkillsStore';
import invalidateSkillQueries from '@/pages/automation/ai/skills/utils/invalidateSkillQueries';
import {isSkillComposerCopilotContext} from '@/pages/automation/ai/skills/utils/skillComposerCopilotContext';
import {parseJson} from '@/shared/components/ai-chat/messages/toToolResultDataPart';
import useCopilotPostTurnRegistry from '@/shared/components/copilot/stores/useCopilotPostTurnRegistry';
import useCopilotStateContributorRegistry from '@/shared/components/copilot/stores/useCopilotStateContributorRegistry';
import {Source, useCopilotStore} from '@/shared/components/copilot/stores/useCopilotStore';
import useCopilotToolResultHandlerRegistry from '@/shared/components/copilot/stores/useCopilotToolResultHandlerRegistry';
import {AI_SKILLS_SETTINGS_PATH, AI_SKILL_COMPOSER_SETTINGS_PATH} from '@/shared/navigation/settingsPaths';
import {useQueryClient} from '@tanstack/react-query';
import {useCallback, useEffect} from 'react';
import {useMatch, useNavigate, useParams} from 'react-router-dom';

type AiSkillsRouteType = 'composer' | 'detail' | 'list';

interface CreatedAiSkillI {
    id?: number | string;
}

const determineRoute = (composerRoute: boolean, skillId: string | undefined): AiSkillsRouteType => {
    if (composerRoute) {
        return 'composer';
    }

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

    const composerMatch = useMatch(AI_SKILL_COMPOSER_SETTINGS_PATH);

    const navigate = useNavigate();

    const queryClient = useQueryClient();

    const route = determineRoute(composerMatch != null, skillId);

    const isComposerView = route === 'composer';
    const isDetailView = route === 'detail';

    let headerTitle = 'AI Skills';

    if (isComposerView) {
        headerTitle = 'Create Skill With AI';
    } else if (isDetailView) {
        headerTitle = skillsHeaderInfo.title ?? 'Skill';
    }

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
            const {context} = useCopilotStore.getState();

            if (createdSkillId == null || context.source !== Source.SKILLS) {
                return;
            }

            if (isSkillComposerCopilotContext(context)) {
                useAiSkillsStore.getState().setComposerCreatedSkillId(String(createdSkillId));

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
        } else if (route !== 'detail' && skillsView === 'detail') {
            closeSkillDetail();
        }
    }, [closeSkillDetail, openSkillDetail, route, selectedSkillId, skillId, skillsView]);

    return {
        handleBack,
        headerTitle,
        isComposerView,
        isDetailView,
        showSearchAndCreate,
        showToolbar,
    };
}
