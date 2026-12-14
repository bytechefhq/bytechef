import Button from '@/components/Button/Button';
import CopyButton from '@/components/CopyButton/CopyButton';
import {DropdownMenu, DropdownMenuContent, DropdownMenuTrigger} from '@/components/DropdownMenu/DropdownMenu';
import {type ListDataTableFeaturesType} from '@/shared/components/list2/ListDataTable';
import {createColumnHelper} from '@tanstack/react-table';
import {EllipsisVerticalIcon} from 'lucide-react';
import {type ReactNode} from 'react';
import {twMerge} from 'tailwind-merge';

import {KEY_ROW_AREA_CLASS_NAMES, KEY_SORT_KEY_LABELS, type KeyListItemI} from '../utils/keyList';
import ListDateCell from './ListDateCell';

export interface KeyListRowI extends KeyListItemI {
    menuItems?: ReactNode;
}

export interface KeyListColumnLabelsI {
    copyKeyLabel?: string;
    keyColumnLabel: string;
}

const columnHelper = createColumnHelper<ListDataTableFeaturesType, KeyListRowI>();

export const getKeyListColumns = ({copyKeyLabel, keyColumnLabel}: KeyListColumnLabelsI) =>
    columnHelper.columns([
        columnHelper.accessor('name', {
            cell: (info) => (
                <div className={KEY_ROW_AREA_CLASS_NAMES.name}>
                    <span className="min-w-0 truncate text-sm font-medium">{info.getValue()}</span>
                </div>
            ),
            header: KEY_SORT_KEY_LABELS.name,
        }),
        columnHelper.accessor('keyValue', {
            cell: (info) => {
                const keyValue = info.getValue();

                return (
                    <div className={twMerge(KEY_ROW_AREA_CLASS_NAMES.key, 'group/key gap-0.5')}>
                        <span
                            className="min-w-0 truncate font-mono text-xs text-content-neutral-secondary"
                            title={keyValue}
                        >
                            {keyValue}
                        </span>

                        {copyKeyLabel && keyValue && (
                            <CopyButton
                                aria-label={copyKeyLabel}
                                className="opacity-0 group-hover/key:opacity-100 focus-visible:opacity-100"
                                iconClassName="text-content-neutral-tertiary"
                                size="iconXs"
                                value={keyValue}
                                variant="ghost"
                            />
                        )}
                    </div>
                );
            },
            header: keyColumnLabel,
            id: 'key',
        }),
        columnHelper.accessor('createdDate', {
            cell: (info) => (
                <ListDateCell className={KEY_ROW_AREA_CLASS_NAMES.created} date={info.getValue()} label="Created" />
            ),
            header: KEY_SORT_KEY_LABELS.created,
            id: 'created',
        }),
        columnHelper.accessor('lastUsedDate', {
            cell: (info) => (
                <ListDateCell
                    className={KEY_ROW_AREA_CLASS_NAMES.lastUsed}
                    date={info.getValue()}
                    emptyText="Never"
                    label="Last used"
                />
            ),
            header: KEY_SORT_KEY_LABELS.lastUsed,
            id: 'lastUsed',
        }),
        columnHelper.accessor('createdBy', {
            cell: (info) => (
                <div
                    className={twMerge(
                        KEY_ROW_AREA_CLASS_NAMES.createdBy,
                        'truncate text-sm text-content-neutral-secondary'
                    )}
                    title={info.getValue()}
                >
                    {info.getValue()}
                </div>
            ),
            header: 'Created by',
        }),
        columnHelper.display({
            cell: ({row}) => (
                <div className={KEY_ROW_AREA_CLASS_NAMES.menu}>
                    {row.original.menuItems && (
                        <DropdownMenu>
                            <DropdownMenuTrigger asChild>
                                <Button
                                    aria-label={`More actions for ${row.original.name}`}
                                    icon={<EllipsisVerticalIcon />}
                                    size="icon"
                                    variant="ghost"
                                />
                            </DropdownMenuTrigger>

                            <DropdownMenuContent align="end">{row.original.menuItems}</DropdownMenuContent>
                        </DropdownMenu>
                    )}
                </div>
            ),
            id: 'menu',
        }),
    ]);
