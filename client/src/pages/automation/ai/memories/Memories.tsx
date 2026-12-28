import MemoryDialogs from '@/pages/automation/ai/memories/dialogs/MemoryDialogs';
import useMemoryDialogTargets from '@/pages/automation/ai/memories/hooks/useMemoryDialogTargets';
import useMemoryFilters from '@/pages/automation/ai/memories/hooks/useMemoryFilters';
import {type MemoryOwnerType} from '@/pages/automation/ai/memories/hooks/useOwnedAiAutoMemories';
import {useMemo, useState} from 'react';

import MemoriesPageLayout from './components/MemoriesPageLayout';
import MemoriesTableRow from './components/MemoriesTableRow';
import {filterMemoriesBySearchTerm} from './components/memoriesTableUtils';

const AGENTS_EMPTY_STATE_DESCRIPTION =
    'AI agents that use the Auto Memory tool store what is worth keeping here, such as user preferences and project decisions. You can inspect, edit or delete each memory.';

const HUB_EMPTY_STATE_DESCRIPTION =
    'The AI Hub assistant stores what is worth keeping about you here, such as your preferences and decisions. You and organization admins can see these memories.';

interface MemoriesProps {
    owner?: MemoryOwnerType;
    tabbed?: boolean;
}

const Memories = ({owner = 'all', tabbed}: MemoriesProps) => {
    const [searchTerm, setSearchTerm] = useState('');

    const {
        currentEnvironmentId,
        currentWorkspaceId,
        filterGroups,
        filterLoadError,
        getUserLabel,
        isDeletable,
        isEditable,
        isLoading,
        loadError,
        memories,
        showUsers,
    } = useMemoryFilters(owner);

    const dialogTargets = useMemoryDialogTargets(memories);

    const filteredMemories = useMemo(() => filterMemoriesBySearchTerm(memories, searchTerm), [memories, searchTerm]);

    return (
        <MemoriesPageLayout
            columnTitles={showUsers ? ['User', 'Description'] : ['Description']}
            description="Facts the agent has stored while working in this workspace."
            emptyStateDescription={owner === 'user' ? HUB_EMPTY_STATE_DESCRIPTION : AGENTS_EMPTY_STATE_DESCRIPTION}
            filterGroups={filterGroups}
            filterLoadError={filterLoadError}
            isLoading={isLoading}
            loadError={loadError}
            onSearchTermChange={setSearchTerm}
            rows={filteredMemories.map((memory) => (
                <MemoriesTableRow
                    deletable={isDeletable(memory)}
                    editable={isEditable(memory)}
                    key={memory.id}
                    memory={memory}
                    onDelete={(target) => dialogTargets.setDeleteTargetId(target.id)}
                    onEdit={(target) => dialogTargets.setEditTargetId(target.id)}
                    onView={(target) => dialogTargets.setViewTargetId(target.id)}
                >
                    {showUsers && <td className="px-4 py-2 text-sm">{getUserLabel(memory)}</td>}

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
