import {
    type AiAutoMemoryI,
    type AiAutoMemoryPrincipalI,
    useAiAutoMemoriesQuery,
    useAiAutoMemoryPrincipalsQuery,
} from '@/pages/automation/ai/memories/hooks/useAiAutoMemories';
import {
    type MemoryOwnerType,
    useOwnedAiAutoMemories,
} from '@/pages/automation/ai/memories/hooks/useOwnedAiAutoMemories';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {type FilterGroupI} from '@/shared/components/filters/FilterMenu';
import {useIsTenantAdmin} from '@/shared/hooks/useIsTenantAdmin';
import {useAiAgentsQuery} from '@/shared/middleware/graphql';
import {useAuthenticationStore} from '@/shared/stores/useAuthenticationStore';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {useMemo, useState} from 'react';

const ALL = 'ALL';

const NO_AGENT = 'NO_AGENT';

const getPrincipalKey = (principal: Pick<AiAutoMemoryPrincipalI, 'principalId' | 'principalType'>) =>
    `${principal.principalType}:${principal.principalId}`;

const useMemoryFilters = (owner: MemoryOwnerType) => {
    const [selectedAgentKey, setSelectedAgentKey] = useState(ALL);
    const [selectedPrincipalKey, setSelectedPrincipalKey] = useState(ALL);

    const accountId = useAuthenticationStore((state) => state.account?.id);
    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);
    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);

    const isAdmin = useIsTenantAdmin();

    const {
        data: allPrincipals,
        isError: isPrincipalsError,
        refetch: refetchPrincipals,
    } = useAiAutoMemoryPrincipalsQuery(currentWorkspaceId, currentEnvironmentId);

    const {
        data: agentsData,
        isError: isAgentsError,
        refetch: refetchAgents,
    } = useAiAgentsQuery(
        {workspaceId: String(currentWorkspaceId)},
        {enabled: owner !== 'user' && currentWorkspaceId !== undefined && currentWorkspaceId > 0}
    );

    const selectedPrincipal = allPrincipals?.find((principal) => getPrincipalKey(principal) === selectedPrincipalKey);

    const {
        data: allMemories,
        error: memoriesError,
        isError: isMemoriesError,
        isLoading,
        refetch: refetchMemories,
    } = useAiAutoMemoriesQuery(
        currentWorkspaceId,
        currentEnvironmentId,
        selectedPrincipal?.principalType,
        selectedPrincipal?.principalId
    );

    const {memories: ownedMemories, principals} = useOwnedAiAutoMemories(owner, allMemories, allPrincipals);

    const agentNames = useMemo(
        () =>
            agentsData &&
            new Map(agentsData.aiAgents.map((agent) => [agent.projectWorkflowUuid, agent.title || agent.name])),
        [agentsData]
    );

    const agentOptions = useMemo(() => {
        if (!agentNames || !ownedMemories) {
            return [];
        }

        const usedAgentKeys = new Set(ownedMemories.map((memory) => getAgentKey(memory, agentNames)));

        const options = [...agentNames]
            .filter(([workflowUuid]) => usedAgentKeys.has(workflowUuid) || workflowUuid === selectedAgentKey)
            .map(([workflowUuid, name]) => ({label: name, value: workflowUuid}))
            .sort((firstOption, secondOption) => firstOption.label.localeCompare(secondOption.label));

        if (selectedAgentKey === NO_AGENT || (options.length > 0 && usedAgentKeys.has(NO_AGENT))) {
            options.push({label: 'No agent', value: NO_AGENT});
        }

        return options;
    }, [agentNames, ownedMemories, selectedAgentKey]);

    const activeAgentKey = agentOptions.some((option) => option.value === selectedAgentKey) ? selectedAgentKey : ALL;

    const memories = useMemo(
        () =>
            activeAgentKey === ALL || !agentNames
                ? ownedMemories
                : ownedMemories?.filter((memory) => getAgentKey(memory, agentNames) === activeAgentKey),
        [activeAgentKey, agentNames, ownedMemories]
    );

    const filterGroups = useMemo<FilterGroupI[]>(() => {
        const groups: FilterGroupI[] = [];

        const addPrincipalGroup = (key: string, label: string, groupPrincipals: AiAutoMemoryPrincipalI[]) => {
            if (groupPrincipals.length === 0) {
                return;
            }

            const value =
                selectedPrincipal && groupPrincipals.includes(selectedPrincipal)
                    ? getPrincipalKey(selectedPrincipal)
                    : ALL;

            groups.push({
                allValue: ALL,
                key,
                label,
                onChange: (principalKey) => {
                    if (principalKey !== value) {
                        setSelectedPrincipalKey(principalKey);
                    }
                },
                options: [
                    {label: 'All', value: ALL},
                    ...groupPrincipals.map((principal) => ({
                        label: principal.label,
                        value: getPrincipalKey(principal),
                    })),
                ],
                value,
            });
        };

        if (isAdmin) {
            addPrincipalGroup(
                'user',
                'User',
                principals?.filter((principal) => principal.principalType === 'USER') || []
            );
        }

        if (owner !== 'user') {
            addPrincipalGroup(
                'owner',
                'Project Deployment',
                principals?.filter((principal) => !isAdmin || principal.principalType !== 'USER') || []
            );
        }

        if (agentOptions.length > 0) {
            groups.push({
                allValue: ALL,
                key: 'agent',
                label: 'Agent',
                onChange: setSelectedAgentKey,
                options: [{label: 'All', value: ALL}, ...agentOptions],
                value: activeAgentKey,
            });
        }

        return groups;
    }, [activeAgentKey, agentOptions, isAdmin, owner, principals, selectedPrincipal]);

    const principalsByKey = useMemo(
        () => new Map(allPrincipals?.map((principal) => [getPrincipalKey(principal), principal])),
        [allPrincipals]
    );

    const isOwnMemory = (memory: AiAutoMemoryI) =>
        memory.principalType === 'USER' && (!isAdmin || memory.principalId === accountId);

    const getUserLabel = (memory: AiAutoMemoryI) => {
        if (memory.principalType !== 'USER') {
            return '';
        }

        if (isOwnMemory(memory)) {
            return 'You';
        }

        return principalsByKey.get(getPrincipalKey(memory))?.label || `User ${memory.principalId}`;
    };

    const getFilterLoadError = () => {
        const principalsMissing = isPrincipalsError && !allPrincipals && (owner !== 'user' || isAdmin);
        const agentsMissing = isAgentsError && !agentsData;

        if (!principalsMissing && !agentsMissing) {
            return undefined;
        }

        const messages: string[] = [];

        if (principalsMissing) {
            messages.push(getPrincipalsLoadMessage(owner, isAdmin));
        }

        if (agentsMissing) {
            messages.push('Could not load agents, so the Agent filter is unavailable.');
        }

        return {
            message: messages.join(' '),
            onRetry: () => {
                if (principalsMissing) {
                    void refetchPrincipals();
                }

                if (agentsMissing) {
                    void refetchAgents();
                }
            },
        };
    };

    return {
        currentEnvironmentId,
        currentWorkspaceId,
        filterGroups,
        filterLoadError: getFilterLoadError(),
        getUserLabel,
        isDeletable: (memory: AiAutoMemoryI) => memory.principalType === 'USER' || isAdmin,
        isEditable: (memory: AiAutoMemoryI) => (memory.principalType === 'USER' ? isOwnMemory(memory) : isAdmin),
        isLoading,
        loadError:
            isMemoriesError && memories === undefined
                ? {
                      message: memoriesError?.message || 'The memories could not be loaded.',
                      onRetry: () => refetchMemories(),
                  }
                : undefined,
        memories,
        showUsers:
            isAdmin &&
            (owner === 'user' ||
                !!ownedMemories?.some((memory) => memory.principalType === 'USER' && !isOwnMemory(memory))),
    };
};

function getAgentKey(memory: AiAutoMemoryI, agentNames: Map<string, string>) {
    return memory.workflowUuid && agentNames.has(memory.workflowUuid) ? memory.workflowUuid : NO_AGENT;
}

function getPrincipalsLoadMessage(owner: MemoryOwnerType, isAdmin: boolean) {
    if (owner === 'user') {
        return 'Could not load memory owners, so user names and the User filter are unavailable.';
    }

    if (owner === 'all' && isAdmin) {
        return 'Could not load memory owners, so user names and the User and Project Deployment filters are unavailable.';
    }

    return 'Could not load memory owners, so the Project Deployment filter is unavailable.';
}

export default useMemoryFilters;
