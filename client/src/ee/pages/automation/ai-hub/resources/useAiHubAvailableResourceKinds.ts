import {AI_HUB_RESOURCE_KINDS} from '@/ee/pages/automation/ai-hub/resources/aiHubResources';
import {type AiHubResourceTabKindType} from '@/ee/pages/automation/ai-hub/stores/useAiHubTabsStore';
import {useApplicationInfoStore} from '@/shared/stores/useApplicationInfoStore';

export default function useAiHubAvailableResourceKinds(): AiHubResourceTabKindType[] {
    const assetFileEnabled = useApplicationInfoStore((state) => state.assetFile.enabled);
    const knowledgeBaseEnabled = useApplicationInfoStore((state) => state.ai.knowledgeBase.enabled);

    return AI_HUB_RESOURCE_KINDS.filter(
        (kind) => (kind !== 'file' || assetFileEnabled) && (kind !== 'knowledgeBase' || knowledgeBaseEnabled)
    );
}
