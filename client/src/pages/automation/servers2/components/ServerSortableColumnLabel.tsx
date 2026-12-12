import {
    DEFAULT_SERVER_SORT_DIRECTIONS,
    type ServerSortKeyType,
    getServerSortDirectionLabel,
} from '@/pages/automation/servers2/utils/serverStatus';
import ListColumnSortButton, {LIST_COLUMN_HEADER_TEXT_CLASS_NAME} from '@/shared/components/list2/ListColumnSortButton';
import {type ListSortI} from '@/shared/components/list2/listSort';

interface ServerSortableColumnLabelProps {
    label: string;
    onColumnSortClick?: (key: ServerSortKeyType) => void;
    sort?: ListSortI<ServerSortKeyType>;
    sortKey: ServerSortKeyType;
}

const ServerSortableColumnLabel = ({label, onColumnSortClick, sort, sortKey}: ServerSortableColumnLabelProps) => {
    if (!onColumnSortClick || !sort) {
        return <span className={LIST_COLUMN_HEADER_TEXT_CLASS_NAME}>{label}</span>;
    }

    return (
        <ListColumnSortButton<ServerSortKeyType>
            defaultDirection={DEFAULT_SERVER_SORT_DIRECTIONS[sortKey]}
            directionLabel={getServerSortDirectionLabel}
            label={label}
            onSortClick={onColumnSortClick}
            sort={sort}
            sortKey={sortKey}
        />
    );
};

export default ServerSortableColumnLabel;
