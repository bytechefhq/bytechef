import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import useEeEdition from '@/shared/edition/useEeEdition';
import {useHasWorkspaceScope} from '@/shared/hooks/useHasWorkspaceScope';
import {useWorkspaceAppsQuery} from '@/shared/middleware/graphql';
import {useMemo} from 'react';

const useWorkspaceApps = () => {
    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);

    const eeEdition = useEeEdition();

    const canViewApps = useHasWorkspaceScope(currentWorkspaceId, 'APP_VIEW');

    const appsEnabled = eeEdition && canViewApps && currentWorkspaceId !== undefined;

    const {data} = useWorkspaceAppsQuery({workspaceId: String(currentWorkspaceId)}, {enabled: appsEnabled});

    const apps = useMemo(() => (appsEnabled ? (data?.apps ?? []) : []), [appsEnabled, data]);

    return {apps, appsEnabled};
};

export default useWorkspaceApps;
