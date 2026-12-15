import MemoryDialogs from '@/pages/automation/ai/memories/dialogs/MemoryDialogs';
import useMemoryDialogTargets from '@/pages/automation/ai/memories/hooks/useMemoryDialogTargets';
import {
    type MemoryOwnerType,
    useOwnedAiAutoMemories,
} from '@/pages/automation/ai/memories/hooks/useOwnedAiAutoMemories';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {type FilterGroupI} from '@/shared/components/filters/FilterMenu';
import {useIsTenantAdmin} from '@/shared/hooks/useIsTenantAdmin';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {useMemo, useState} from 'react';

import MemoriesPageLayout from './components/MemoriesPageLayout';
import MemoriesTableRow from './components/MemoriesTableRow';
import {filterMemoriesBySearchTerm} from './components/memoriesTableUtils';
import {
    AI_AUTO_MEMORY_TYPES,
    AI_AUTO_MEMORY_TYPE_META,
    AiAutoMemoryPrincipalI,
    AiAutoMemoryTypeType,
    useAiAutoMemoriesQuery,
    useAiAutoMemoryPrincipalsQuery,
} from './hooks/useAiAutoMemories';

type FilterValueType = AiAutoMemoryTypeType | 'ALL';

const AGENTS_EMPTY_STATE_DESCRIPTION =
    'AI agents that use the Auto Memory tool store what is worth keeping here, such as user preferences and project decisions. You can inspect, edit or delete each memory.';

const ALL_OWNERS = 'ALL_OWNERS';

const HUB_EMPTY_STATE_DESCRIPTION =
    'The AI Hub assistant stores what is worth keeping about you here, such as your preferences and decisions. Only you can see these memories.';

function principalKey(principal: AiAutoMemoryPrincipalI): string {
    return `${principal.principalType}:${principal.principalId}`;
}

const FILTER_ITEMS: {label: string; value: FilterValueType}[] = [
    {label: 'All', value: 'ALL'},
    ...AI_AUTO_MEMORY_TYPES.map((memoryType) => ({
        label: AI_AUTO_MEMORY_TYPE_META[memoryType].label,
        value: memoryType,
    })),
];

interface MemoriesProps {
    owner?: MemoryOwnerType;
    tabbed?: boolean;
}

const Memories = ({owner = 'all', tabbed}: MemoriesProps) => {
    const [activeFilter, setActiveFilter] = useState<FilterValueType>('ALL');
    const [searchTerm, setSearchTerm] = useState('');
    const [selectedPrincipalKey, setSelectedPrincipalKey] = useState<string | null>(null);

    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);
    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);

    const isAdmin = useIsTenantAdmin();

    const {
        data: allPrincipals,
        isError: isPrincipalsError,
        refetch: refetchPrincipals,
    } = useAiAutoMemoryPrincipalsQuery(currentWorkspaceId, currentEnvironmentId);

    const memoryType = activeFilter === 'ALL' ? undefined : activeFilter;

    const selectedPrincipal = allPrincipals?.find((principal) => principalKey(principal) === selectedPrincipalKey);

    const {
        data: allMemories,
        error: memoriesError,
        isError: isMemoriesError,
        isLoading,
        refetch: refetchMemories,
    } = useAiAutoMemoriesQuery(
        currentWorkspaceId,
        currentEnvironmentId,
        memoryType,
        selectedPrincipal?.principalType,
        selectedPrincipal?.principalId
    );

    const {memories, principals} = useOwnedAiAutoMemories(owner, allMemories, allPrincipals);

    const dialogTargets = useMemoryDialogTargets(memories);

    const filterGroups = useMemo<FilterGroupI[]>(() => {
        const groups: FilterGroupI[] = [];

        if (principals && principals.length > 0) {
            groups.push({
                allValue: ALL_OWNERS,
                key: 'owner',
                label: 'Project Deployment',
                onChange: (value) => setSelectedPrincipalKey(value === ALL_OWNERS ? null : value),
                options: [
                    {label: 'All', value: ALL_OWNERS},
                    ...principals.map((principal) => ({
                        label: principal.label,
                        value: principalKey(principal),
                    })),
                ],
                value: selectedPrincipal ? principalKey(selectedPrincipal) : ALL_OWNERS,
            });
        }

        groups.push({
            allValue: 'ALL',
            key: 'type',
            label: 'Type',
            onChange: (value) => setActiveFilter(value as FilterValueType),
            options: FILTER_ITEMS,
            value: activeFilter,
        });

        return groups;
    }, [activeFilter, principals, selectedPrincipal]);

    const filteredMemories = useMemo(() => filterMemoriesBySearchTerm(memories, searchTerm), [memories, searchTerm]);

    const showLoadError = isMemoriesError && memories === undefined;

    return (
        <MemoriesPageLayout
            columnTitles={['Description']}
            description="Facts the agent has stored while working in this workspace."
            emptyStateDescription={owner === 'user' ? HUB_EMPTY_STATE_DESCRIPTION : AGENTS_EMPTY_STATE_DESCRIPTION}
            filterGroups={filterGroups}
            filterLoadError={
                isPrincipalsError && owner !== 'user'
                    ? {
                          message: 'Could not load memory owners, so the Project Deployment filter is unavailable.',
                          onRetry: () => refetchPrincipals(),
                      }
                    : undefined
            }
            isLoading={isLoading}
            loadError={
                showLoadError
                    ? {
                          message: memoriesError?.message || 'The memories could not be loaded.',
                          onRetry: () => refetchMemories(),
                      }
                    : undefined
            }
            onSearchTermChange={setSearchTerm}
            rows={filteredMemories.map((memory) => (
                <MemoriesTableRow
                    key={memory.id}
                    memory={memory}
                    mutable={memory.principalType === 'USER' || isAdmin}
                    onDelete={(target) => dialogTargets.setDeleteTargetId(target.id)}
                    onEdit={(target) => dialogTargets.setEditTargetId(target.id)}
                    onView={(target) => dialogTargets.setViewTargetId(target.id)}
                >
                    <td className="max-w-sm px-4 py-2 text-sm text-muted-foreground">
                        <span className="line-clamp-2">{memory.description || ''}</span>
                    </td>
                </MemoriesTableRow>
            ))}
            searchTerm={searchTerm}
            tabbed={tabbed}
            totalCount={memories?.length ?? 0}
        >
            {currentWorkspaceId !== undefined && (
                <>
                    <MemoryDialogs
                        dialogTargets={dialogTargets}
                        environmentId={currentEnvironmentId}
                        workspaceId={currentWorkspaceId}
                    />
                </>
            )}
        </MemoriesPageLayout>
    );
};

export default Memories;
