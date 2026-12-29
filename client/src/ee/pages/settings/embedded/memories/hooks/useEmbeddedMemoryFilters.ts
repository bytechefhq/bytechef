import {
    EmbeddedAiAutoMemoryConnectedUserI,
    EmbeddedAiAutoMemoryI,
    getConnectedUserLabel,
    useEmbeddedAiAutoMemoriesQuery,
    useEmbeddedAiAutoMemoryConnectedUsersQuery,
} from '@/ee/pages/settings/embedded/memories/hooks/useEmbeddedAiAutoMemories';
import {type FilterGroupI} from '@/shared/components/filters/FilterMenu';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {useMemo, useState} from 'react';

const ALL = 'ALL';

interface EmbeddedMemoryLoadErrorI {
    message: string;
    onRetry: () => void;
}

interface UseEmbeddedMemoryFiltersI {
    currentEnvironmentId: number;
    filterGroups: FilterGroupI[];
    filterLoadError?: EmbeddedMemoryLoadErrorI;
    isLoading: boolean;
    loadError?: EmbeddedMemoryLoadErrorI;
    memories: EmbeddedAiAutoMemoryI[] | undefined;
}

export default function useEmbeddedMemoryFilters(): UseEmbeddedMemoryFiltersI {
    const [selectedConnectedUser, setSelectedConnectedUser] = useState<EmbeddedAiAutoMemoryConnectedUserI | null>(null);

    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);

    const {
        data: connectedUsers,
        isError: isConnectedUsersError,
        refetch: refetchConnectedUsers,
    } = useEmbeddedAiAutoMemoryConnectedUsersQuery(currentEnvironmentId);

    const {
        data: memories,
        error: memoriesError,
        isError: isMemoriesError,
        isLoading,
        refetch: refetchMemories,
    } = useEmbeddedAiAutoMemoriesQuery(currentEnvironmentId, selectedConnectedUser?.id);

    const connectedUserOptions = useMemo(() => {
        const listedConnectedUsers = connectedUsers || [];

        if (
            selectedConnectedUser &&
            !listedConnectedUsers.some((connectedUser) => connectedUser.id === selectedConnectedUser.id)
        ) {
            return [...listedConnectedUsers, selectedConnectedUser];
        }

        return listedConnectedUsers;
    }, [connectedUsers, selectedConnectedUser]);

    const filterGroups = useMemo<FilterGroupI[]>(() => {
        const groups: FilterGroupI[] = [];

        if (connectedUserOptions.length > 0) {
            groups.push({
                allValue: ALL,
                key: 'connectedUser',
                label: 'Connected User',
                onChange: (value) =>
                    setSelectedConnectedUser(
                        connectedUserOptions.find((connectedUser) => String(connectedUser.id) === value) || null
                    ),
                options: [
                    {label: 'All', value: ALL},
                    ...connectedUserOptions.map((connectedUser) => ({
                        label: getConnectedUserLabel(connectedUser),
                        value: String(connectedUser.id),
                    })),
                ],
                value: selectedConnectedUser ? String(selectedConnectedUser.id) : ALL,
            });
        }

        return groups;
    }, [connectedUserOptions, selectedConnectedUser]);

    const filterLoadError = isConnectedUsersError
        ? {
              message: 'Could not load connected users, so the Connected User filter is unavailable.',
              onRetry: () => refetchConnectedUsers(),
          }
        : undefined;

    const loadError =
        isMemoriesError && memories === undefined
            ? {
                  message: memoriesError?.message || 'The memories could not be loaded.',
                  onRetry: () => refetchMemories(),
              }
            : undefined;

    return {currentEnvironmentId, filterGroups, filterLoadError, isLoading, loadError, memories};
}
