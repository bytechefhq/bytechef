import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {useHasWorkspaceScope} from '@/shared/hooks/useHasWorkspaceScope';

export const useAddMcpServerAllowed = () => {
    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    return useHasWorkspaceScope(currentWorkspaceId, 'CONNECTION_CREATE');
};
