import {
    AppAgentFieldsFragment,
    AppNeedChoicesInput,
    useAppAgentsQuery,
    useAppInstanceAgentsQuery,
} from '@/shared/middleware/graphql';
import {useCallback, useMemo} from 'react';

export type AppAgentType = AppAgentFieldsFragment;

export interface AppAgentRefI {
    projectUuid: string;
    workflowUuid: string;
}

interface UseAppAgentsProps {
    appId?: string;
    appInstanceId?: string;
    choices?: AppNeedChoicesInput;
    editedAgents?: AppAgentRefI[];
    enabled?: boolean;
    projectVersion?: number;
}

const NO_AGENTS: AppAgentRefI[] = [];

const isSameAgent = (first: AppAgentRefI, second: AppAgentRefI) =>
    first.projectUuid === second.projectUuid && first.workflowUuid === second.workflowUuid;

const useAppAgents = ({
    appId,
    appInstanceId,
    choices,
    editedAgents = NO_AGENTS,
    enabled = true,
    projectVersion,
}: UseAppAgentsProps) => {
    const {
        data: appInstanceAgentsData,
        isError: appInstanceAgentsError,
        refetch: refetchAppInstanceAgents,
    } = useAppInstanceAgentsQuery(
        projectVersion == null
            ? {appInstanceId: appInstanceId!}
            : {appInstanceId: appInstanceId!, choices, projectVersion},
        {enabled: enabled && !!appInstanceId}
    );

    const {
        data: appAgentsData,
        isError: appAgentsError,
        refetch: refetchAppAgents,
    } = useAppAgentsQuery({appId: appId!}, {enabled: enabled && !!appId});

    const savedAgents = appAgentsData?.appAgents;

    const unsavedAgents = useMemo(
        () =>
            savedAgents
                ? editedAgents
                      .filter(
                          (editedAgent, index) =>
                              !!editedAgent.projectUuid &&
                              !!editedAgent.workflowUuid &&
                              !savedAgents.some((savedAgent) => isSameAgent(savedAgent, editedAgent)) &&
                              editedAgents.findIndex((agent) => isSameAgent(agent, editedAgent)) === index
                      )
                      .map(({projectUuid, workflowUuid}) => ({key: workflowUuid, projectUuid, workflowUuid}))
                : [],
        [editedAgents, savedAgents]
    );

    const hasUnsavedAgents = enabled && !!appId && unsavedAgents.length > 0;

    const {
        data: unsavedAgentsData,
        isError: unsavedAgentsError,
        refetch: refetchUnsavedAgents,
    } = useAppAgentsQuery({agents: unsavedAgents, appId: appId!}, {enabled: hasUnsavedAgents});

    const appAgents = useMemo<AppAgentType[]>(
        () => [
            ...(appInstanceAgentsData?.appInstanceAgents ?? []),
            ...(savedAgents ?? []),
            ...((hasUnsavedAgents && unsavedAgentsData?.appAgents) || []),
        ],
        [appInstanceAgentsData, hasUnsavedAgents, savedAgents, unsavedAgentsData]
    );

    const getAbilities = useCallback(
        (agent: AppAgentRefI) => appAgents.find((appAgent) => isSameAgent(appAgent, agent))?.abilities,
        [appAgents]
    );

    const retry = () => {
        if (appInstanceId) {
            void refetchAppInstanceAgents();
        }

        if (appId) {
            void refetchAppAgents();
        }

        if (hasUnsavedAgents) {
            void refetchUnsavedAgents();
        }
    };

    return {
        appAgents,
        failed:
            (!appInstanceAgentsData && appInstanceAgentsError) ||
            (!appAgentsData && appAgentsError) ||
            (hasUnsavedAgents && !unsavedAgentsData && unsavedAgentsError),
        getAbilities,
        loaded:
            (!appInstanceId || !!appInstanceAgentsData) &&
            (!appId || !!appAgentsData) &&
            (!hasUnsavedAgents || !!unsavedAgentsData),
        outdated: appInstanceAgentsError || appAgentsError || (hasUnsavedAgents && unsavedAgentsError),
        retry,
    };
};

export default useAppAgents;
