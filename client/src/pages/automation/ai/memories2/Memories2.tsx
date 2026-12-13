import {findMemory} from '@/pages/automation/ai/memories/components/memoriesTableUtils';
import MemoryDeleteDialog from '@/pages/automation/ai/memories/dialogs/MemoryDeleteDialog';
import MemoryDetailDialog from '@/pages/automation/ai/memories/dialogs/MemoryDetailDialog';
import MemoryEditDialog from '@/pages/automation/ai/memories/dialogs/MemoryEditDialog';
import {
    AI_AUTO_MEMORY_TYPES,
    AI_AUTO_MEMORY_TYPE_META,
    AiAutoMemoryPrincipalI,
    AiAutoMemoryTypeType,
    useAiAutoMemoriesQuery,
    useAiAutoMemoryPrincipalsQuery,
} from '@/pages/automation/ai/memories/hooks/useAiAutoMemories';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {type FilterGroupI} from '@/shared/components/filters/FilterMenu';
import {useIsTenantAdmin} from '@/shared/hooks/useIsTenantAdmin';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {useMemo, useState} from 'react';
import {twMerge} from 'tailwind-merge';

import {type MemoryColumnI} from './components/MemoriesListSkeleton';
import MemoriesPageLayout2 from './components/MemoriesPageLayout2';
import MemoryRow2 from './components/MemoryRow2';
import {MEMORY_ROW_AREA_CLASS_NAMES, MEMORY_ROW_GRID_CLASS_NAME} from './components/memoryRowGrid';

type TypeFilterValueType = AiAutoMemoryTypeType | 'ALL';

const ALL_OWNERS = 'ALL_OWNERS';

const COLUMNS: MemoryColumnI[] = [{area: 'description', label: 'Description'}];

const TYPE_FILTER_OPTIONS: {label: string; value: TypeFilterValueType}[] = [
    {label: 'All', value: 'ALL'},
    ...AI_AUTO_MEMORY_TYPES.map((memoryType) => ({
        label: AI_AUTO_MEMORY_TYPE_META[memoryType].label,
        value: memoryType,
    })),
];

const getPrincipalKey = (principal: AiAutoMemoryPrincipalI) => `${principal.principalType}:${principal.principalId}`;

const Memories2 = () => {
    const [deleteTargetId, setDeleteTargetId] = useState<number | null>(null);
    const [editTargetId, setEditTargetId] = useState<number | null>(null);
    const [selectedPrincipalKey, setSelectedPrincipalKey] = useState<string | null>(null);
    const [typeFilter, setTypeFilter] = useState<TypeFilterValueType>('ALL');
    const [viewTargetId, setViewTargetId] = useState<number | null>(null);

    const currentWorkspaceId = useWorkspaceStore((state) => state.currentWorkspaceId);
    const currentEnvironmentId = useEnvironmentStore((state) => state.currentEnvironmentId);

    const isAdmin = useIsTenantAdmin();

    const {
        data: principals,
        isError: isPrincipalsError,
        refetch: refetchPrincipals,
    } = useAiAutoMemoryPrincipalsQuery(currentWorkspaceId, currentEnvironmentId);

    const selectedPrincipal = principals?.find((principal) => getPrincipalKey(principal) === selectedPrincipalKey);

    const {
        data: memories,
        error: memoriesError,
        isError: isMemoriesError,
        isLoading,
        refetch: refetchMemories,
    } = useAiAutoMemoriesQuery(
        currentWorkspaceId,
        currentEnvironmentId,
        typeFilter === 'ALL' ? undefined : typeFilter,
        selectedPrincipal?.principalType,
        selectedPrincipal?.principalId
    );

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
                        value: getPrincipalKey(principal),
                    })),
                ],
                value: selectedPrincipal ? getPrincipalKey(selectedPrincipal) : ALL_OWNERS,
            });
        }

        groups.push({
            allValue: 'ALL',
            key: 'type',
            label: 'Type',
            onChange: (value) => setTypeFilter(value as TypeFilterValueType),
            options: TYPE_FILTER_OPTIONS,
            value: typeFilter,
        });

        return groups;
    }, [principals, selectedPrincipal, typeFilter]);

    const deleteTarget = useMemo(() => findMemory(memories, deleteTargetId), [deleteTargetId, memories]);
    const editTarget = useMemo(() => findMemory(memories, editTargetId), [editTargetId, memories]);
    const viewTarget = useMemo(() => findMemory(memories, viewTargetId), [memories, viewTargetId]);

    return (
        <MemoriesPageLayout2
            columns={COLUMNS}
            description="Facts agents stored while working in this workspace."
            emptyStateDescription="AI agents that use the Auto Memory tool store what is worth keeping here, such as user preferences and project decisions. You can inspect, edit or delete each memory."
            filterGroups={filterGroups}
            filterLoadError={
                isPrincipalsError
                    ? {
                          message: 'Could not load memory owners, so the Project Deployment filter is unavailable.',
                          onRetry: () => refetchPrincipals(),
                      }
                    : undefined
            }
            gridClassName={MEMORY_ROW_GRID_CLASS_NAME}
            isLoading={isLoading}
            loadError={
                isMemoriesError && memories === undefined
                    ? {
                          message: memoriesError?.message || 'The memories could not be loaded.',
                          onRetry: () => refetchMemories(),
                      }
                    : undefined
            }
            memories={memories}
            renderRow={(memory) => (
                <MemoryRow2
                    gridClassName={MEMORY_ROW_GRID_CLASS_NAME}
                    key={memory.id}
                    memory={memory}
                    mutable={memory.principalType === 'USER' || isAdmin}
                    onDelete={(target) => setDeleteTargetId(target.id)}
                    onEdit={(target) => setEditTargetId(target.id)}
                    onView={(target) => setViewTargetId(target.id)}
                >
                    <p
                        className={twMerge(
                            MEMORY_ROW_AREA_CLASS_NAMES.description,
                            'line-clamp-2 text-sm text-content-neutral-secondary'
                        )}
                    >
                        {memory.description || ''}
                    </p>
                </MemoryRow2>
            )}
        >
            {currentWorkspaceId !== undefined && (
                <>
                    <MemoryDetailDialog
                        memory={viewTarget}
                        onClose={() => setViewTargetId(null)}
                        open={viewTarget !== null}
                        workspaceId={currentWorkspaceId}
                    />

                    <MemoryEditDialog
                        environmentId={currentEnvironmentId}
                        memory={editTarget}
                        onClose={() => setEditTargetId(null)}
                        open={editTargetId !== null}
                        workspaceId={currentWorkspaceId}
                    />

                    <MemoryDeleteDialog
                        environmentId={currentEnvironmentId}
                        memory={deleteTarget}
                        onClose={() => setDeleteTargetId(null)}
                        open={deleteTarget !== null}
                        workspaceId={currentWorkspaceId}
                    />
                </>
            )}
        </MemoriesPageLayout2>
    );
};

export default Memories2;
