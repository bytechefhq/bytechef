import {MissingAppNeedType} from '@/pages/automation/apps/utils/appDeployedNeeds';
import {useAppMissingNeedsQuery} from '@/shared/middleware/graphql';
import {useMemo} from 'react';

interface AppInstanceMissingNeedsTargetI {
    enabled: boolean;
    id: string;
    inVersion: boolean;
    projectVersion?: number | null;
}

const EMPTY_MISSING_NEEDS: MissingAppNeedType[] = [];

export default function useAppInstanceMissingNeeds(
    appInstance: AppInstanceMissingNeedsTargetI,
    deploymentProjectVersion: number | undefined
): MissingAppNeedType[] {
    const {data} = useAppMissingNeedsQuery(
        {appInstanceId: appInstance.id, projectVersion: appInstance.projectVersion ?? deploymentProjectVersion ?? 0},
        {
            enabled:
                appInstance.inVersion &&
                !appInstance.enabled &&
                (appInstance.projectVersion ?? deploymentProjectVersion) !== undefined,
        }
    );

    return useMemo(
        () =>
            appInstance.inVersion && !appInstance.enabled
                ? (data?.appMissingNeeds ?? EMPTY_MISSING_NEEDS)
                : EMPTY_MISSING_NEEDS,
        [appInstance.enabled, appInstance.inVersion, data]
    );
}
