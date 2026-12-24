import {MissingAppNeedType} from '@/pages/automation/apps/utils/appDeployedNeeds';
import {useAppMissingNeedsQuery} from '@/shared/middleware/graphql';
import {useMemo} from 'react';

interface AppInstanceMissingNeedsTargetI {
    enabled: boolean;
    id: string;
    inVersion: boolean;
    movedLinks: unknown[];
    projectVersion?: number | null;
}

const EMPTY_MISSING_NEEDS: MissingAppNeedType[] = [];

export default function useAppInstanceMissingNeeds(
    appInstance: AppInstanceMissingNeedsTargetI,
    deploymentProjectVersion: number | undefined
): MissingAppNeedType[] {
    const needsConfirmation = appInstance.inVersion && (!appInstance.enabled || appInstance.movedLinks.length > 0);

    const {data} = useAppMissingNeedsQuery(
        {appInstanceId: appInstance.id, projectVersion: appInstance.projectVersion ?? deploymentProjectVersion ?? 0},
        {
            enabled: needsConfirmation && (appInstance.projectVersion ?? deploymentProjectVersion) !== undefined,
        }
    );

    return useMemo(
        () => (needsConfirmation ? (data?.appMissingNeeds ?? EMPTY_MISSING_NEEDS) : EMPTY_MISSING_NEEDS),
        [data, needsConfirmation]
    );
}
