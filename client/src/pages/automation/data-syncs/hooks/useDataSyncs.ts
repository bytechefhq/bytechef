import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {useWorkspaceScopeState} from '@/shared/hooks/useHasWorkspaceScope';
import {useDataSyncsQuery} from '@/shared/middleware/graphql';
import {useMemo} from 'react';

const useDataSyncs = () => {
    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const {
        editionUnknown,
        error: scopeError,
        granted,
        loading: scopeIsLoading,
    } = useWorkspaceScopeState(currentWorkspaceId, 'DATA_SYNC_VIEW');

    const {
        data,
        error: dataSyncsError,
        isLoading: dataSyncsQueryIsLoading,
    } = useDataSyncsQuery({workspaceId: currentWorkspaceId + ''}, {enabled: granted || scopeError});

    const dataSyncs = useMemo(() => (data?.dataSyncs ?? []).filter((dataSync) => dataSync != null), [data]);

    const dataSyncsIsLoading = dataSyncsQueryIsLoading || editionUnknown || scopeIsLoading;

    return {dataSyncs, dataSyncsError, dataSyncsIsLoading};
};

export default useDataSyncs;
