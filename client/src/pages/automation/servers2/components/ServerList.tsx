import Button from '@/components/Button/Button';
import {LIST_BODY_CLASS_NAME, LIST_CONTAINER_CLASS_NAME} from '@/shared/components/list2/ListToolbar';
import {type ListSortI} from '@/shared/components/list2/listSort';
import {LIST_VIEW_TRANSITION_CSS} from '@/shared/components/list2/listViewTransition';
import {ReactNode} from 'react';
import {twMerge} from 'tailwind-merge';

import {type ServerListEntryI, type ServerSortKeyType, type ServerStatusFilterType} from '../utils/serverStatus';
import {ServerListColumnHeader} from './ServerListSkeleton';

interface ServerListProps<ServerType extends ServerListEntryI> {
    emptyStatusMessages: Record<ServerStatusFilterType, string>;
    listLabel: string;
    listSearchText: string;
    onClearListFilters: () => void;
    onColumnSortClick: (key: ServerSortKeyType) => void;
    renderServer: (server: ServerType) => ReactNode;
    servers: ServerType[];
    sort: ListSortI<ServerSortKeyType>;
    statusFilter: ServerStatusFilterType;
    toolsLabel: string;
}

const ServerList = <ServerType extends ServerListEntryI>({
    emptyStatusMessages,
    listLabel,
    listSearchText,
    onClearListFilters,
    onColumnSortClick,
    renderServer,
    servers,
    sort,
    statusFilter,
    toolsLabel,
}: ServerListProps<ServerType>) => {
    const trimmedSearchText = listSearchText.trim();

    let clearLabel = 'Show all';

    if (trimmedSearchText && statusFilter !== 'all') {
        clearLabel = 'Clear search and status';
    } else if (trimmedSearchText) {
        clearLabel = 'Clear search';
    }

    return (
        <div className={twMerge(LIST_CONTAINER_CLASS_NAME, LIST_BODY_CLASS_NAME)}>
            <style>{LIST_VIEW_TRANSITION_CSS}</style>

            <div className="overflow-hidden rounded-md border border-stroke-neutral-secondary">
                {servers.length > 0 ? (
                    <>
                        <ServerListColumnHeader
                            onColumnSortClick={onColumnSortClick}
                            sort={sort}
                            toolsLabel={toolsLabel}
                        />

                        <ul aria-label={listLabel} role="list">
                            {servers.map(renderServer)}
                        </ul>
                    </>
                ) : (
                    <div className="flex flex-col items-center gap-3 px-4 py-12 text-center">
                        <p className="text-sm text-content-neutral-secondary">
                            {trimmedSearchText
                                ? `No ${listLabel} match “${trimmedSearchText}”.`
                                : emptyStatusMessages[statusFilter]}
                        </p>

                        <Button label={clearLabel} onClick={onClearListFilters} size="sm" variant="outline" />
                    </div>
                )}
            </div>
        </div>
    );
};

export default ServerList;
