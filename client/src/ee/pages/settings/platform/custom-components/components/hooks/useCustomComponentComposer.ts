import {parseJson} from '@/shared/components/ai-chat/messages/toToolResultDataPart';
import useCopilotPostTurnRegistry from '@/shared/components/copilot/stores/useCopilotPostTurnRegistry';
import {Source} from '@/shared/components/copilot/stores/useCopilotStore';
import useCopilotToolResultHandlerRegistry from '@/shared/components/copilot/stores/useCopilotToolResultHandlerRegistry';
import {CUSTOM_COMPONENTS_SETTINGS_PATH} from '@/shared/navigation/settingsPaths';
import {useQueryClient} from '@tanstack/react-query';
import {useCallback, useEffect, useRef} from 'react';
import {useNavigate} from 'react-router-dom';

interface CreatedCustomComponentI {
    id?: number;
}

export default function useCustomComponentComposer() {
    const createdCustomComponentIdRef = useRef<number | null>(null);

    const navigate = useNavigate();
    const queryClient = useQueryClient();

    const handleClose = useCallback(() => navigate(CUSTOM_COMPONENTS_SETTINGS_PATH), [navigate]);

    useEffect(() => {
        return useCopilotToolResultHandlerRegistry.getState().register('createCustomComponent', (content) => {
            const createdCustomComponent = parseJson<CreatedCustomComponentI>(content, 'createCustomComponent result');

            if (createdCustomComponent?.id != null) {
                createdCustomComponentIdRef.current = createdCustomComponent.id;
            }
        });
    }, []);

    useEffect(() => {
        return useCopilotPostTurnRegistry.getState().register(Source.CUSTOM_COMPONENT, () => {
            void queryClient.invalidateQueries({queryKey: ['customComponents']});

            if (createdCustomComponentIdRef.current != null) {
                void navigate(`${CUSTOM_COMPONENTS_SETTINGS_PATH}/${createdCustomComponentIdRef.current}`);
            }
        });
    }, [navigate, queryClient]);

    return {handleClose};
}
