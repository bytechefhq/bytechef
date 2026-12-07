import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {DEVELOPMENT_ENVIRONMENT} from '@/shared/constants';
import useNavigateInEnvironment from '@/shared/hooks/useNavigateInEnvironment';
import {useCallback} from 'react';

export default function useOpenWorkspaceProjects() {
    const setCurrentWorkspaceId = useWorkspaceStore((state) => state.setCurrentWorkspaceId);

    const navigateInEnvironment = useNavigateInEnvironment();

    return useCallback(
        (workspaceId: number) => {
            setCurrentWorkspaceId(workspaceId);
            navigateInEnvironment(DEVELOPMENT_ENVIRONMENT, '/automation/projects');
        },
        [navigateInEnvironment, setCurrentWorkspaceId]
    );
}
