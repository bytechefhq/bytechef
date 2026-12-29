import useEmbeddedMemoryFilters from '@/ee/pages/settings/embedded/memories/hooks/useEmbeddedMemoryFilters';
import MemoriesPageLayout from '@/pages/automation/ai/memories/components/MemoriesPageLayout';
import MemoriesTableRow from '@/pages/automation/ai/memories/components/MemoriesTableRow';
import {filterMemoriesBySearchTerm} from '@/pages/automation/ai/memories/components/memoriesTableUtils';
import MemoryDialogs from '@/pages/automation/ai/memories/dialogs/MemoryDialogs';
import {MemoryDialogDataContext} from '@/pages/automation/ai/memories/dialogs/memoryDialogData';
import useMemoryDialogTargets from '@/pages/automation/ai/memories/hooks/useMemoryDialogTargets';
import {useMemo, useState} from 'react';

import {
    EMBEDDED_MEMORY_DIALOG_DATA,
    EMBEDDED_MEMORY_WORKSPACE_ID,
    EmbeddedAiAutoMemoryI,
    getConnectedUserLabel,
} from './hooks/useEmbeddedAiAutoMemories';

interface EmbeddedMemoryCellsPropsI {
    memory: EmbeddedAiAutoMemoryI;
}

const EmbeddedMemorySourceName = ({memory}: EmbeddedMemoryCellsPropsI) => {
    if (memory.principalType === 'PROJECT_DEPLOYMENT') {
        return <span className="text-sm">{memory.automation?.name || 'Custom workflows'}</span>;
    }

    if (memory.integration) {
        return <span className="text-sm">{memory.integration.name || memory.integration.componentName}</span>;
    }

    return <span className="text-sm text-muted-foreground">Deleted integration</span>;
};

const EmbeddedMemoryCells = ({memory}: EmbeddedMemoryCellsPropsI) => (
    <>
        <td className="px-4 py-2">
            {memory.connectedUser ? (
                <div className="flex flex-col">
                    <span className="text-sm">{getConnectedUserLabel(memory.connectedUser)}</span>

                    {getConnectedUserLabel(memory.connectedUser) !== memory.connectedUser.externalId && (
                        <span className="text-xs text-muted-foreground">{memory.connectedUser.externalId}</span>
                    )}
                </div>
            ) : (
                <span className="text-sm text-muted-foreground">Deleted connected user</span>
            )}
        </td>

        <td className="px-4 py-2">
            <div className="flex flex-col">
                <EmbeddedMemorySourceName memory={memory} />

                <span className="text-xs text-muted-foreground">
                    {memory.principalType === 'PROJECT_DEPLOYMENT' ? 'Automation' : 'Integration'}
                </span>
            </div>
        </td>
    </>
);

const EmbeddedMemories = () => {
    const [searchTerm, setSearchTerm] = useState('');

    const {currentEnvironmentId, filterGroups, filterLoadError, isLoading, loadError, memories} =
        useEmbeddedMemoryFilters();

    const dialogTargets = useMemoryDialogTargets(memories);

    const filteredMemories = useMemo(() => filterMemoriesBySearchTerm(memories, searchTerm), [memories, searchTerm]);

    return (
        <MemoryDialogDataContext.Provider value={EMBEDDED_MEMORY_DIALOG_DATA}>
            <MemoriesPageLayout
                columnTitles={['Connected User', 'Source']}
                description="Facts integration and automation agents stored for each connected user."
                emptyStateDescription="Integration and automation agents that use the Auto Memory tool store what they learn about each connected user here. You can inspect, edit or delete each memory."
                filterGroups={filterGroups}
                filterLoadError={filterLoadError}
                isLoading={isLoading}
                loadError={loadError}
                onSearchTermChange={setSearchTerm}
                rows={filteredMemories.map((memory) => (
                    <MemoriesTableRow
                        deletable
                        editable
                        key={memory.id}
                        memory={memory}
                        onDelete={(target) => dialogTargets.setDeleteTargetId(target.id)}
                        onEdit={(target) => dialogTargets.setEditTargetId(target.id)}
                        onView={(target) => dialogTargets.setViewTargetId(target.id)}
                    >
                        <EmbeddedMemoryCells memory={memory} />
                    </MemoriesTableRow>
                ))}
                searchTerm={searchTerm}
                totalCount={memories?.length ?? 0}
            >
                <MemoryDialogs
                    dialogTargets={dialogTargets}
                    environmentId={currentEnvironmentId}
                    workspaceId={EMBEDDED_MEMORY_WORKSPACE_ID}
                />
            </MemoriesPageLayout>
        </MemoryDialogDataContext.Provider>
    );
};

export default EmbeddedMemories;
