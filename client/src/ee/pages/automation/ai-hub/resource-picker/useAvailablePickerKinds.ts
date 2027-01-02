import {isWorkspaceIdKnown} from '@/ee/pages/automation/ai-hub/chats/isWorkspaceIdKnown';
import {type PickerKindType, SORTED_PICKER_KINDS} from '@/ee/pages/automation/ai-hub/resource-picker/pickerKinds';
import useCanCreateApps from '@/pages/automation/apps/hooks/useCanCreateApps';
import {DEVELOPMENT_ENVIRONMENT} from '@/shared/constants';
import {useIsTenantAdmin} from '@/shared/hooks/useIsTenantAdmin';
import {useApplicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';

const ADMIN_KINDS: PickerKindType[] = ['apiConnector', 'codeWorkflow', 'componentRule', 'customComponent'];
const DEVELOPMENT_KINDS: PickerKindType[] = ['byteChefApp', 'codeWorkflow', 'dataSync', 'project'];

export default function useAvailablePickerKinds(workspaceId: number): PickerKindType[] {
    const assetFileEnabled = useApplicationInfoStore((state) => state.assetFile.enabled);
    const knowledgeBaseEnabled = useApplicationInfoStore((state) => state.ai.knowledgeBase.enabled);
    const development = useEnvironmentStore((state) => state.currentEnvironmentId === DEVELOPMENT_ENVIRONMENT);

    const canManageApps = useCanCreateApps(isWorkspaceIdKnown(workspaceId) ? workspaceId : undefined);
    const tenantAdmin = useIsTenantAdmin();

    return SORTED_PICKER_KINDS.filter(
        (kind) =>
            (kind !== 'byteChefApp' || canManageApps) &&
            (kind !== 'file' || assetFileEnabled) &&
            (kind !== 'knowledgeBase' || knowledgeBaseEnabled) &&
            (kind !== 'projectDeployment' || !development) &&
            (development || !DEVELOPMENT_KINDS.includes(kind)) &&
            (tenantAdmin || !ADMIN_KINDS.includes(kind))
    );
}
