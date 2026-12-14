import Button from '@/components/Button/Button';
import {
    DropdownMenu,
    DropdownMenuContent,
    DropdownMenuItem,
    DropdownMenuTrigger,
} from '@/components/DropdownMenu/DropdownMenu';
import ListItemExpandButton from '@/shared/components/ListItemExpandButton';
import ListDateCell from '@/shared/components/api-keys2/components/ListDateCell';
import ListColumnSortButton, {LIST_COLUMN_HEADER_TEXT_CLASS_NAME} from '@/shared/components/list2/ListColumnSortButton';
import {type ListDataTableFeaturesType} from '@/shared/components/list2/ListDataTable';
import {type ListSortI} from '@/shared/components/list2/listSort';
import {createColumnHelper} from '@tanstack/react-table';
import {EllipsisVerticalIcon, Trash2Icon, UserXIcon} from 'lucide-react';
import {twMerge} from 'tailwind-merge';

import {
    DEFAULT_REGISTERED_CLIENT_SORT_DIRECTIONS,
    REGISTERED_CLIENT_ROW_AREA_CLASS_NAMES,
    REGISTERED_CLIENT_SORT_KEY_LABELS,
    type RegisteredClientListItemI,
    type RegisteredClientSortKeyType,
    formatUserCount,
    getRegisteredClientSortDirectionLabel,
} from './registeredClientList';

export interface RegisteredClientListColumnOptionsI {
    onColumnSortClick?: (key: RegisteredClientSortKeyType) => void;
    onDeleteClick?: (item: RegisteredClientListItemI) => void;
    onRevokeClick?: (item: RegisteredClientListItemI) => void;
    sort?: ListSortI<RegisteredClientSortKeyType>;
}

const columnHelper = createColumnHelper<ListDataTableFeaturesType, RegisteredClientListItemI>();

export const getRegisteredClientListColumns = ({
    onColumnSortClick,
    onDeleteClick,
    onRevokeClick,
    sort,
}: RegisteredClientListColumnOptionsI) => {
    const renderSortableHeader = (key: RegisteredClientSortKeyType) => {
        const label = REGISTERED_CLIENT_SORT_KEY_LABELS[key];

        if (!onColumnSortClick || !sort) {
            return <span className={LIST_COLUMN_HEADER_TEXT_CLASS_NAME}>{label}</span>;
        }

        return (
            <ListColumnSortButton<RegisteredClientSortKeyType>
                defaultDirection={DEFAULT_REGISTERED_CLIENT_SORT_DIRECTIONS[key]}
                directionLabel={getRegisteredClientSortDirectionLabel}
                label={label}
                onSortClick={onColumnSortClick}
                sort={sort}
                sortKey={key}
            />
        );
    };

    return columnHelper.columns([
        columnHelper.display({
            cell: ({row}) => (
                <div className={REGISTERED_CLIENT_ROW_AREA_CLASS_NAMES.expand}>
                    <ListItemExpandButton className="mr-0" label={`Show grants for ${row.original.name}`} />
                </div>
            ),
            id: 'expand',
        }),
        columnHelper.accessor('name', {
            cell: (info) => (
                <div className={REGISTERED_CLIENT_ROW_AREA_CLASS_NAMES.name}>
                    <span className="min-w-0 truncate text-sm font-medium">{info.getValue()}</span>
                </div>
            ),
            header: () => renderSortableHeader('name'),
        }),
        columnHelper.accessor('clientId', {
            cell: (info) => (
                <div
                    className={twMerge(
                        REGISTERED_CLIENT_ROW_AREA_CLASS_NAMES.clientId,
                        'truncate font-mono text-xs text-content-neutral-secondary'
                    )}
                    title={info.getValue()}
                >
                    {info.getValue()}
                </div>
            ),
            header: 'Client ID',
        }),
        columnHelper.accessor('scopes', {
            cell: (info) => {
                const scopesText = info.getValue().join(', ');

                return (
                    <div
                        className={twMerge(
                            REGISTERED_CLIENT_ROW_AREA_CLASS_NAMES.scopes,
                            'truncate text-sm text-content-neutral-secondary'
                        )}
                        title={scopesText}
                    >
                        {scopesText}
                    </div>
                );
            },
            header: 'Scopes',
        }),
        columnHelper.accessor('issuedDate', {
            cell: (info) => (
                <ListDateCell
                    className={REGISTERED_CLIENT_ROW_AREA_CLASS_NAMES.issued}
                    date={info.getValue()}
                    label="Issued"
                />
            ),
            header: () => renderSortableHeader('issued'),
            id: 'issued',
        }),
        columnHelper.accessor('grantCount', {
            cell: (info) => (
                <div
                    className={twMerge(
                        REGISTERED_CLIENT_ROW_AREA_CLASS_NAMES.grants,
                        'text-sm whitespace-nowrap text-content-neutral-secondary tabular-nums'
                    )}
                >
                    {formatUserCount(info.getValue())}
                </div>
            ),
            header: () => renderSortableHeader('grants'),
            id: 'grants',
        }),
        columnHelper.display({
            cell: ({row}) => {
                const item = row.original;

                return (
                    <div className={REGISTERED_CLIENT_ROW_AREA_CLASS_NAMES.menu}>
                        <DropdownMenu>
                            <DropdownMenuTrigger asChild>
                                <Button
                                    aria-label={`More actions for ${item.name}`}
                                    icon={<EllipsisVerticalIcon />}
                                    size="icon"
                                    variant="ghost"
                                />
                            </DropdownMenuTrigger>

                            <DropdownMenuContent align="end">
                                {item.registeredClient.deletable ? (
                                    <DropdownMenuItem
                                        icon={<Trash2Icon />}
                                        label="Delete"
                                        onClick={() => onDeleteClick?.(item)}
                                        variant="destructive"
                                    />
                                ) : (
                                    <DropdownMenuItem
                                        icon={<UserXIcon />}
                                        label="Revoke all grants"
                                        onClick={() => onRevokeClick?.(item)}
                                        variant="destructive"
                                    />
                                )}
                            </DropdownMenuContent>
                        </DropdownMenu>
                    </div>
                );
            },
            id: 'menu',
        }),
    ]);
};
