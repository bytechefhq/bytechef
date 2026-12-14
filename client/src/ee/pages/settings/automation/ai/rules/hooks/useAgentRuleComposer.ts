import {
    AGENT_RULES_PATHS,
    type AgentRulesLevelType,
} from '@/ee/pages/settings/automation/ai/rules/utils/agentRulesLevel';
import {parseJson} from '@/shared/components/ai-chat/messages/toToolResultDataPart';
import useCopilotPostTurnRegistry from '@/shared/components/copilot/stores/useCopilotPostTurnRegistry';
import {Source} from '@/shared/components/copilot/stores/useCopilotStore';
import useCopilotToolResultHandlerRegistry from '@/shared/components/copilot/stores/useCopilotToolResultHandlerRegistry';
import {useQueryClient} from '@tanstack/react-query';
import {useCallback, useEffect, useRef} from 'react';
import {useNavigate} from 'react-router-dom';

interface CreatedComponentRuleI {
    componentRuleId?: number;
}

export default function useAgentRuleComposer(level: AgentRulesLevelType) {
    const ruleCreatedRef = useRef(false);

    const navigate = useNavigate();
    const queryClient = useQueryClient();

    const handleClose = useCallback(() => navigate(AGENT_RULES_PATHS[level]), [level, navigate]);

    useEffect(() => {
        return useCopilotToolResultHandlerRegistry.getState().register('createComponentRule', (content) => {
            const createdComponentRule = parseJson<CreatedComponentRuleI>(content, 'createComponentRule result');

            if (createdComponentRule?.componentRuleId != null) {
                ruleCreatedRef.current = true;
            }
        });
    }, []);

    useEffect(() => {
        return useCopilotPostTurnRegistry.getState().register(Source.COMPONENT_RULE, () => {
            void queryClient.invalidateQueries({queryKey: ['ComponentRules']});

            if (ruleCreatedRef.current) {
                void handleClose();
            }
        });
    }, [handleClose, queryClient]);

    return {handleClose};
}
