import Button from '@/components/Button/Button';
import CopyButton from '@/components/CopyButton/CopyButton';
import {DropdownMenu, DropdownMenuContent, DropdownMenuTrigger} from '@/components/DropdownMenu/DropdownMenu';
import {LIST_ROW_CLASS_NAME, LIST_ROW_CONTENT_CLASS_NAME, listRowAttributes} from '@/shared/components/list2/ListTable';
import {EllipsisVerticalIcon} from 'lucide-react';
import {type ReactNode} from 'react';
import {twMerge} from 'tailwind-merge';

import {KEY_ROW_AREA_CLASS_NAMES, KEY_ROW_GRID_CLASS_NAME, type KeyListItemI} from '../utils/keyList';
import ListDateCell from './ListDateCell';

interface KeyListRowProps {
    copyKeyLabel?: string;
    item: KeyListItemI;
    menuItems?: ReactNode;
    viewTransitionPrefix: string;
}

const KeyListRow = ({copyKeyLabel, item, menuItems, viewTransitionPrefix}: KeyListRowProps) => (
    <li
        className={LIST_ROW_CLASS_NAME}
        data-key-id={item.id}
        {...listRowAttributes(`${viewTransitionPrefix}-${item.id}`)}
    >
        <div
            className={twMerge(
                KEY_ROW_GRID_CLASS_NAME,
                LIST_ROW_CONTENT_CLASS_NAME,
                'transition-colors hover:bg-surface-neutral-primary-hover'
            )}
        >
            <div className={KEY_ROW_AREA_CLASS_NAMES.name}>
                <span className="min-w-0 truncate text-sm font-medium">{item.name}</span>
            </div>

            <div className={twMerge(KEY_ROW_AREA_CLASS_NAMES.key, 'group/key gap-0.5')}>
                <span
                    className="min-w-0 truncate font-mono text-xs text-content-neutral-secondary"
                    title={item.keyValue}
                >
                    {item.keyValue}
                </span>

                {copyKeyLabel && item.keyValue && (
                    <CopyButton
                        aria-label={copyKeyLabel}
                        className="opacity-0 group-hover/key:opacity-100 focus-visible:opacity-100"
                        iconClassName="text-content-neutral-tertiary"
                        size="iconXs"
                        value={item.keyValue}
                        variant="ghost"
                    />
                )}
            </div>

            <ListDateCell className={KEY_ROW_AREA_CLASS_NAMES.created} date={item.createdDate} label="Created" />

            <ListDateCell
                className={KEY_ROW_AREA_CLASS_NAMES.lastUsed}
                date={item.lastUsedDate}
                emptyText="Never"
                label="Last used"
            />

            <div
                className={twMerge(
                    KEY_ROW_AREA_CLASS_NAMES.createdBy,
                    'truncate text-sm text-content-neutral-secondary'
                )}
                title={item.createdBy}
            >
                {item.createdBy}
            </div>

            <div className={KEY_ROW_AREA_CLASS_NAMES.menu}>
                {menuItems && (
                    <DropdownMenu>
                        <DropdownMenuTrigger asChild>
                            <Button
                                aria-label={`More actions for ${item.name}`}
                                icon={<EllipsisVerticalIcon />}
                                size="icon"
                                variant="ghost"
                            />
                        </DropdownMenuTrigger>

                        <DropdownMenuContent align="end">{menuItems}</DropdownMenuContent>
                    </DropdownMenu>
                )}
            </div>
        </div>
    </li>
);

export default KeyListRow;
