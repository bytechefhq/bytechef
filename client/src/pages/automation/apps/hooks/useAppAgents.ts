import {AppAgentFieldsFragment, useAppAgentsQuery, useAppInstanceAgentsQuery} from '@/shared/middleware/graphql';
import {useCallback, useMemo} from 'react';

export type AppAgentType = AppAgentFieldsFragment;

export interface AppAgentRefI {
    projectUuid: string;
    workflowUuid: string;
}

interface UseAppAgentsProps {
    appId?: string;
    appInstanceId?: string;
    enabled?: boolean;
}

const useAppAgents = ({appId, appInstanceId, enabled = true}: UseAppAgentsProps) => {
    const {data: appInstanceAgentsData, isError: appInstanceAgentsError} = useAppInstanceAgentsQuery(
        {appInstanceId: appInstanceId!},
        {enabled: enabled && !!appInstanceId}
    );

    const {data: appAgentsData, isError: appAgentsError} = useAppAgentsQuery(
        {appId: appId!},
        {enabled: enabled && !!appId}
    );

    const appAgents = useMemo<AppAgentType[]>(
        () => [...(appInstanceAgentsData?.appInstanceAgents ?? []), ...(appAgentsData?.appAgents ?? [])],
        [appAgentsData, appInstanceAgentsData]
    );

    const getAbilities = useCallback(
        ({projectUuid, workflowUuid}: AppAgentRefI) =>
            appAgents.find((appAgent) => appAgent.projectUuid === projectUuid && appAgent.workflowUuid === workflowUuid)
                ?.abilities,
        [appAgents]
    );

    return {
        appAgents,
        failed: (!appInstanceAgentsData && appInstanceAgentsError) || (!appAgentsData && appAgentsError),
        getAbilities,
        loaded: (!appInstanceId || !!appInstanceAgentsData) && (!appId || !!appAgentsData),
    };
};

export default useAppAgents;
