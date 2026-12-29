import {
    EMBEDDED_MEMORY_DIALOG_DATA,
    EMBEDDED_MEMORY_WORKSPACE_ID,
    EmbeddedAiAutoMemoryI,
    getConnectedUserLabel,
} from '@/ee/pages/settings/embedded/memories/hooks/useEmbeddedAiAutoMemories';
import useEmbeddedMemoryFilters from '@/ee/pages/settings/embedded/memories/hooks/useEmbeddedMemoryFilters';
import MemoryDialogs from '@/pages/automation/ai/memories/dialogs/MemoryDialogs';
import {MemoryDialogDataContext} from '@/pages/automation/ai/memories/dialogs/memoryDialogData';
import useMemoryDialogTargets from '@/pages/automation/ai/memories/hooks/useMemoryDialogTargets';
import {type MemoryColumnI} from '@/pages/automation/ai/memories2/components/MemoriesListSkeleton';
import MemoriesPageLayout2 from '@/pages/automation/ai/memories2/components/MemoriesPageLayout2';
import MemoryRow2 from '@/pages/automation/ai/memories2/components/MemoryRow2';
import {
    EMBEDDED_MEMORY_ROW_GRID_CLASS_NAME,
    MEMORY_ROW_AREA_CLASS_NAMES,
} from '@/pages/automation/ai/memories2/components/memoryRowGrid';
import {twMerge} from 'tailwind-merge';

const COLUMNS: MemoryColumnI[] = [
    {area: 'user', label: 'Connected User'},
    {area: 'source', label: 'Source'},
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
    const {currentEnvironmentId, filterGroups, filterLoadError, isLoading, loadError, memories} =
        useEmbeddedMemoryFilters();

    const dialogTargets = useMemoryDialogTargets(memories);

    return (
        <MemoryDialogDataContext.Provider value={EMBEDDED_MEMORY_DIALOG_DATA}>
            <MemoriesPageLayout2
                columns={COLUMNS}
                description="Facts agents stored for each connected user."
                emptyStateDescription="Integration and automation agents that use the Auto Memory tool store what they learn about each connected user here. You can inspect, edit or delete each memory."
                filterGroups={filterGroups}
                filterLoadError={filterLoadError}
                gridClassName={EMBEDDED_MEMORY_ROW_GRID_CLASS_NAME}
                isLoading={isLoading}
                loadError={loadError}
                memories={memories}
                renderRow={(memory) => (
                    <MemoryRow2
                        deletable
                        editable
                        gridClassName={EMBEDDED_MEMORY_ROW_GRID_CLASS_NAME}
                        key={memory.id}
                        memory={memory}
                        onDelete={(target) => dialogTargets.setDeleteTargetId(target.id)}
                        onEdit={(target) => dialogTargets.setEditTargetId(target.id)}
                        onView={(target) => dialogTargets.setViewTargetId(target.id)}
                    >
                        <EmbeddedMemoryCells memory={memory} />
                    </MemoryRow2>
                )}
            >
                <MemoryDialogs
                    dialogTargets={dialogTargets}
                    environmentId={currentEnvironmentId}
                    workspaceId={EMBEDDED_MEMORY_WORKSPACE_ID}
                />
            </MemoriesPageLayout2>
        </MemoryDialogDataContext.Provider>
    );
};

export default EmbeddedMemories2;
