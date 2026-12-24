import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {useWorkspaceScopeState} from '@/shared/hooks/useHasWorkspaceScope';
import {useAiAgentsQuery} from '@/shared/middleware/graphql';
import {useMemo} from 'react';

const useAgents = () => {
    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const {
        editionUnknown,
        error: scopeError,
        granted,
        loading: scopeIsLoading,
    } = useWorkspaceScopeState(currentWorkspaceId, 'AGENT_VIEW');

    const {
        data,
        error: agentsError,
        isLoading: agentsQueryIsLoading,
    } = useAiAgentsQuery(
        {
            workspaceId: currentWorkspaceId + '',
        },
        {enabled: granted || scopeError}
    );

    const agents = useMemo(() => (data?.aiAgents ?? []).filter((agent) => agent != null), [data]);

    const agentsIsLoading = agentsQueryIsLoading || editionUnknown || scopeIsLoading;

    return {agents, agentsError, agentsIsLoading};
};

export default useAgents;
