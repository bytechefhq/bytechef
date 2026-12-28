import MemoryDialogs from '@/pages/automation/ai/memories/dialogs/MemoryDialogs';
import useMemoryDialogTargets from '@/pages/automation/ai/memories/hooks/useMemoryDialogTargets';
import useMemoryFilters from '@/pages/automation/ai/memories/hooks/useMemoryFilters';
import {type MemoryOwnerType} from '@/pages/automation/ai/memories/hooks/useOwnedAiAutoMemories';
import {twMerge} from 'tailwind-merge';

import {type MemoryColumnI} from './components/MemoriesListSkeleton';
import MemoriesPageLayout2 from './components/MemoriesPageLayout2';
import MemoryRow2 from './components/MemoryRow2';
import {
    MEMORY_ROW_AREA_CLASS_NAMES,
    MEMORY_ROW_GRID_CLASS_NAME,
    USER_MEMORY_ROW_GRID_CLASS_NAME,
} from './components/memoryRowGrid';

const AGENTS_EMPTY_STATE_DESCRIPTION =
    'AI agents that use the Auto Memory tool store what is worth keeping here, such as user preferences and project decisions. You can inspect, edit or delete each memory.';

const HUB_EMPTY_STATE_DESCRIPTION =
    'The AI Hub assistant stores what is worth keeping about you here, such as your preferences and decisions. You and organization admins can see these memories.';

const COLUMNS: MemoryColumnI[] = [{area: 'description', label: 'Description'}];

const USER_COLUMNS: MemoryColumnI[] = [{area: 'user', label: 'User'}, ...COLUMNS];

interface Memories2Props {
    owner?: MemoryOwnerType;
    tabbed?: boolean;
}

const Memories2 = ({owner = 'all', tabbed}: Memories2Props) => {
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

    const gridClassName = showUsers ? USER_MEMORY_ROW_GRID_CLASS_NAME : MEMORY_ROW_GRID_CLASS_NAME;

    return (
        <MemoriesPageLayout2
            columns={showUsers ? USER_COLUMNS : COLUMNS}
            description="Facts agents stored while working in this workspace."
            emptyStateDescription={owner === 'user' ? HUB_EMPTY_STATE_DESCRIPTION : AGENTS_EMPTY_STATE_DESCRIPTION}
            filterGroups={filterGroups}
            filterLoadError={filterLoadError}
            gridClassName={gridClassName}
            isLoading={isLoading}
            loadError={loadError}
            memories={memories}
            renderRow={(memory) => (
                <MemoryRow2
                    deletable={isDeletable(memory)}
                    editable={isEditable(memory)}
                    gridClassName={gridClassName}
                    key={memory.id}
                    memory={memory}
                    onDelete={(target) => dialogTargets.setDeleteTargetId(target.id)}
                    onEdit={(target) => dialogTargets.setEditTargetId(target.id)}
                    onView={(target) => dialogTargets.setViewTargetId(target.id)}
                >
                    {showUsers && (
                        <span className={twMerge(MEMORY_ROW_AREA_CLASS_NAMES.user, 'truncate text-sm')}>
                            {getUserLabel(memory)}
                        </span>
                    )}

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
            tabbed={tabbed}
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
        </MemoriesPageLayout2>
    );
};

export default Memories2;
