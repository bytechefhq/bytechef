import {
    type ListSortI,
    type SortDirectionType,
    compareOptionalDates,
    nameCollator,
} from '@/shared/components/list2/listSort';
import {Workspace} from '@/shared/middleware/automation/configuration';

export type WorkspaceSortKeyType = 'created' | 'name';

export const WORKSPACE_SORT_KEYS: WorkspaceSortKeyType[] = ['name', 'created'];

export const WORKSPACE_SORT_KEY_LABELS: Record<WorkspaceSortKeyType, string> = {
    created: 'Created',
    name: 'Name',
};

export const DEFAULT_WORKSPACE_SORT_DIRECTIONS: Record<WorkspaceSortKeyType, SortDirectionType> = {
    created: 'desc',
    name: 'asc',
};

export const DEFAULT_WORKSPACE_SORT: ListSortI<WorkspaceSortKeyType> = {direction: 'asc', key: 'name'};

export const getWorkspaceSortDirectionLabel = (key: WorkspaceSortKeyType, direction: SortDirectionType) => {
    if (key === 'created') {
        return direction === 'desc' ? 'Newest first' : 'Oldest first';
    }

    return direction === 'asc' ? 'A to Z' : 'Z to A';
};

export const matchesWorkspaceSearch = (workspace: Workspace, normalizedSearchText: string) =>
    [workspace.name, workspace.description].some((value) => value?.toLowerCase().includes(normalizedSearchText));

export const compareWorkspaces = (
    firstWorkspace: Workspace,
    secondWorkspace: Workspace,
    sort: ListSortI<WorkspaceSortKeyType>
) => {
    const nameOrder = nameCollator.compare(firstWorkspace.name, secondWorkspace.name);

    if (sort.key === 'name') {
        return sort.direction === 'asc' ? nameOrder : -nameOrder;
    }

    return compareOptionalDates(firstWorkspace.createdDate, secondWorkspace.createdDate, sort.direction) || nameOrder;
};

export const WORKSPACE_ROW_GRID_CLASS_NAME = [
    'grid grid-cols-[minmax(0,1fr)_auto_2.25rem] items-center gap-x-3 gap-y-1 px-3',
    '[grid-template-areas:"name_name_menu"_"._date_."]',
    '@4xl/list2:grid-cols-[minmax(0,1fr)_7rem_2.25rem] @4xl/list2:[grid-template-areas:"name_date_menu"]',
].join(' ');

export const WORKSPACE_ROW_AREA_CLASS_NAMES = {
    date: '[grid-area:date] flex items-center justify-self-end @4xl/list2:justify-self-start',
    menu: '[grid-area:menu]',
    name: '[grid-area:name] flex min-w-0 flex-col',
};
