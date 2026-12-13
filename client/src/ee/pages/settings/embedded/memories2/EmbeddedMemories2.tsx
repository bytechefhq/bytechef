import {
    EMBEDDED_MEMORY_DIALOG_DATA,
    EMBEDDED_MEMORY_WORKSPACE_ID,
    EmbeddedAiAutoMemoryConnectedUserI,
    EmbeddedAiAutoMemoryI,
    getConnectedUserLabel,
    useEmbeddedAiAutoMemoriesQuery,
    useEmbeddedAiAutoMemoryConnectedUsersQuery,
} from '@/ee/pages/settings/embedded/memories/hooks/useEmbeddedAiAutoMemories';
import {findMemory} from '@/pages/automation/ai/memories/components/memoriesTableUtils';
import MemoryDeleteDialog from '@/pages/automation/ai/memories/dialogs/MemoryDeleteDialog';
import MemoryDetailDialog from '@/pages/automation/ai/memories/dialogs/MemoryDetailDialog';
import MemoryEditDialog from '@/pages/automation/ai/memories/dialogs/MemoryEditDialog';
import {MemoryDialogDataContext} from '@/pages/automation/ai/memories/dialogs/memoryDialogData';
import {
    AI_AUTO_MEMORY_TYPES,
    AI_AUTO_MEMORY_TYPE_META,
    AiAutoMemoryTypeType,
} from '@/pages/automation/ai/memories/hooks/useAiAutoMemories';
import {type MemoryColumnI} from '@/pages/automation/ai/memories2/components/MemoriesListSkeleton';
import MemoriesPageLayout2 from '@/pages/automation/ai/memories2/components/MemoriesPageLayout2';
import MemoryRow2 from '@/pages/automation/ai/memories2/components/MemoryRow2';
import {
    EMBEDDED_MEMORY_ROW_GRID_CLASS_NAME,
    MEMORY_ROW_AREA_CLASS_NAMES,
} from '@/pages/automation/ai/memories2/components/memoryRowGrid';
import {type FilterGroupI} from '@/shared/components/filters/FilterMenu';
import {useEnvironmentStore} from '@/shared/stores/useEnvironmentStore';
import {useMemo, useState} from 'react';
import {twMerge} from 'tailwind-merge';

const ALL = 'ALL';

const COLUMNS: MemoryColumnI[] = [
    {area: 'user', label: 'Connected User'},
    {area: 'source', label: 'Source'},
];

const TYPE_FILTER_OPTIONS = [
    {label: 'All', value: ALL},
    ...AI_AUTO_MEMORY_TYPES.map((memoryType) => ({
        label: AI_AUTO_MEMORY_TYPE_META[memoryType].label,
        value: memoryType,
    })),
];

interface EmbeddedMemoryCellsProps {
    memory: EmbeddedAiAutoMemoryI;
}

const getSourceName = (memory: EmbeddedAiAutoMemoryI) => {
    if (memory.principalType === 'PROJECT_DEPLOYMENT') {
        return memory.automation?.name || 'Custom workflows';
    }

    if (memory.integration) {
        return memory.integration.name || memory.integration.componentName || '';
    }

    return undefined;
};

const EmbeddedMemoryCells = ({memory}: EmbeddedMemoryCellsProps) => {
    const connectedUserLabel = memory.connectedUser ? getConnectedUserLabel(memory.connectedUser) : undefined;
    const sourceName = getSourceName(memory);

    return (
        <>
            <div className={twMerge(MEMORY_ROW_AREA_CLASS_NAMES.user, 'flex flex-col')}>
                {memory.connectedUser ? (
                    <>
                        <span className="truncate text-sm">{connectedUserLabel}</span>

                        {connectedUserLabel !== memory.connectedUser.externalId && (
                            <span className="truncate text-xs text-content-neutral-secondary">
                                {memory.connectedUser.externalId}
                            </span>
                        )}
                    </>
                ) : (
                    <span className="text-sm text-content-neutral-secondary">Deleted connected user</span>
                )}
            </div>

            <div className={twMerge(MEMORY_ROW_AREA_CLASS_NAMES.source, 'flex flex-col')}>
                {sourceName === undefined ? (
                    <span className="text-sm text-content-neutral-secondary">Deleted integration</span>
                ) : (
                    <span className="truncate text-sm">{sourceName}</span>
                )}

                <span className="text-xs text-content-neutral-secondary">
                    {memory.principalType === 'PROJECT_DEPLOYMENT' ? 'Automation' : 'Integration'}
                </span>
            </div>
        </>
    );
};

const EmbeddedMemories2 = () => {
    const [deleteTargetId, setDeleteTargetId] = useState<number | null>(null);
    const [editTargetId, setEditTargetId] = useState<number | null>(null);
    const [selectedConnectedUser, setSelectedConnectedUser] = useState<EmbeddedAiAutoMemoryConnectedUserI | null>(null);
    const [selectedMemoryType, setSelectedMemoryType] = useState<AiAutoMemoryTypeType | null>(null);
    const [viewTargetId, setViewTargetId] = useState<number | null>(null);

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

    const deleteTarget = useMemo(() => findMemory(memories, deleteTargetId), [deleteTargetId, memories]);
    const editTarget = useMemo(() => findMemory(memories, editTargetId), [editTargetId, memories]);
    const viewTarget = useMemo(() => findMemory(memories, viewTargetId), [memories, viewTargetId]);

    return (
        <MemoryDialogDataContext.Provider value={EMBEDDED_MEMORY_DIALOG_DATA}>
            <MemoriesPageLayout2
                columns={COLUMNS}
                description="Facts agents stored for each connected user."
                emptyStateDescription="Integration and automation agents that use the Auto Memory tool store what they learn about each connected user here. You can inspect, edit or delete each memory."
                filterGroups={filterGroups}
                filterLoadError={
                    isConnectedUsersError
                        ? {
                              message: 'Could not load connected users, so the Connected User filter is unavailable.',
                              onRetry: () => refetchConnectedUsers(),
                          }
                        : undefined
                }
                gridClassName={EMBEDDED_MEMORY_ROW_GRID_CLASS_NAME}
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
                        gridClassName={EMBEDDED_MEMORY_ROW_GRID_CLASS_NAME}
                        key={memory.id}
                        memory={memory}
                        mutable
                        onDelete={(target) => setDeleteTargetId(target.id)}
                        onEdit={(target) => setEditTargetId(target.id)}
                        onView={(target) => setViewTargetId(target.id)}
                    >
                        <EmbeddedMemoryCells memory={memory} />
                    </MemoryRow2>
                )}
            >
                <MemoryDetailDialog
                    memory={viewTarget}
                    onClose={() => setViewTargetId(null)}
                    open={viewTarget !== null}
                    workspaceId={EMBEDDED_MEMORY_WORKSPACE_ID}
                />

                <MemoryEditDialog
                    environmentId={currentEnvironmentId}
                    memory={editTarget}
                    onClose={() => setEditTargetId(null)}
                    open={editTargetId !== null}
                    workspaceId={EMBEDDED_MEMORY_WORKSPACE_ID}
                />

                <MemoryDeleteDialog
                    environmentId={currentEnvironmentId}
                    memory={deleteTarget}
                    onClose={() => setDeleteTargetId(null)}
                    open={deleteTarget !== null}
                    workspaceId={EMBEDDED_MEMORY_WORKSPACE_ID}
                />
            </MemoriesPageLayout2>
        </MemoryDialogDataContext.Provider>
    );
};

export default EmbeddedMemories2;
