import {
    EmbeddedAiAutoMemoryConnectedUserI,
    EmbeddedAiAutoMemoryI,
    getConnectedUserLabel,
    useEmbeddedAiAutoMemoriesQuery,
    useEmbeddedAiAutoMemoryConnectedUsersQuery,
} from '@/ee/pages/settings/embedded/memories/hooks/useEmbeddedAiAutoMemories';
import {
    AI_AUTO_MEMORY_TYPES,
    AI_AUTO_MEMORY_TYPE_META,
    AiAutoMemoryTypeType,
} from '@/pages/automation/ai/memories/hooks/useAiAutoMemories';
import {type FilterGroupI} from '@/shared/components/filters/FilterMenu';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {useMemo, useState} from 'react';

const ALL = 'ALL';

const TYPE_FILTER_OPTIONS = [
    {label: 'All', value: ALL},
    ...AI_AUTO_MEMORY_TYPES.map((memoryType) => ({
        label: AI_AUTO_MEMORY_TYPE_META[memoryType].label,
        value: memoryType,
    })),
];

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
    const [selectedMemoryType, setSelectedMemoryType] = useState<AiAutoMemoryTypeType | null>(null);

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
    } = useEmbeddedAiAutoMemoriesQuery(
        currentEnvironmentId,
        selectedConnectedUser?.id,
        selectedMemoryType || undefined
    );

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

        groups.push({
            allValue: ALL,
            key: 'type',
            label: 'Type',
            onChange: (value) => setSelectedMemoryType(value === ALL ? null : (value as AiAutoMemoryTypeType)),
            options: TYPE_FILTER_OPTIONS,
            value: selectedMemoryType || ALL,
        });

        return groups;
    }, [connectedUserOptions, selectedConnectedUser, selectedMemoryType]);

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
