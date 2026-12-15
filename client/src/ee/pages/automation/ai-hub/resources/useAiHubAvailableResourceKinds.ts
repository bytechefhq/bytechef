import {AI_HUB_RESOURCE_KINDS} from '@/ee/pages/automation/ai-hub/resources/aiHubResources';
import {type AiHubResourceTabKindType} from '@/ee/pages/automation/ai-hub/stores/useAiHubTabsStore';
import {DEVELOPMENT_ENVIRONMENT} from '@/shared/constants';
import {useApplicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';

export default function useAiHubAvailableResourceKinds(): AiHubResourceTabKindType[] {
    const assetFileEnabled = useApplicationInfoStore((state) => state.assetFile.enabled);
    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);
    const knowledgeBaseEnabled = useApplicationInfoStore((state) => state.ai.knowledgeBase.enabled);

    return AI_HUB_RESOURCE_KINDS.filter(
        (kind) =>
            (kind !== 'file' || assetFileEnabled) &&
            (kind !== 'knowledgeBase' || knowledgeBaseEnabled) &&
            (kind !== 'project' || currentEnvironmentId === DEVELOPMENT_ENVIRONMENT)
    );
}
