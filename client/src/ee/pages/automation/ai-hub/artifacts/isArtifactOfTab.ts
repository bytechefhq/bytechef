import {AiHubChatArtifactI} from '@/ee/pages/automation/ai-hub/chats/aiHubChat';
import {toArtifactType} from '@/ee/pages/automation/ai-hub/chats/hooks/useRecordReferencedArtifacts';
import {findResourceKindByArtifactType} from '@/ee/pages/automation/ai-hub/resources/aiHubResources';
import {type AiHubTabType, getTabResourceId} from '@/ee/pages/automation/ai-hub/stores/useAiHubTabsStore';

export default function isArtifactOfTab(
    {artifactId, type}: Pick<AiHubChatArtifactI, 'artifactId' | 'type'>,
    tab: AiHubTabType
): boolean {
    const resourceKind = findResourceKindByArtifactType(type);

    const isSameType = resourceKind ? tab.kind === resourceKind : toArtifactType(tab) === type;

    return isSameType && getTabResourceId(tab) === artifactId;
}
