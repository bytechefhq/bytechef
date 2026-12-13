import Button from '@/components/Button/Button';
import {
    DropdownMenu,
    DropdownMenuContent,
    DropdownMenuItem,
    DropdownMenuTrigger,
} from '@/components/DropdownMenu/DropdownMenu';
import {Collapsible, CollapsibleContent} from '@/components/ui/collapsible';
import RegisteredClientGrantsTable from '@/ee/pages/settings/platform/registered-clients/components/RegisteredClientGrantsTable';
import ListItemExpandButton from '@/shared/components/ListItemExpandButton';
import ListDateCell from '@/shared/components/api-keys2/components/ListDateCell';
import {LIST_ROW_CLASS_NAME, LIST_ROW_CONTENT_CLASS_NAME, listRowAttributes} from '@/shared/components/list2/ListTable';
import isCollapsibleRowClick, {
    ROW_INTERACTIVE_SELECTORS,
} from '@/shared/components/mcp-server/utils/isCollapsibleRowClick';
import {EllipsisVerticalIcon, Trash2Icon, UserXIcon} from 'lucide-react';
import {useState} from 'react';
import {twMerge} from 'tailwind-merge';

import {
    REGISTERED_CLIENT_ROW_AREA_CLASS_NAMES,
    REGISTERED_CLIENT_ROW_GRID_CLASS_NAME,
    type RegisteredClientListItemI,
    formatUserCount,
} from '../utils/registeredClientList';

const INTERACTIVE_SELECTORS = [...ROW_INTERACTIVE_SELECTORS, '[role="dialog"]', '[role="menu"]'];

interface RegisteredClientRow2Props {
    item: RegisteredClientListItemI;
    onDeleteClick: (item: RegisteredClientListItemI) => void;
    onRevokeClick: (item: RegisteredClientListItemI) => void;
}

const RegisteredClientRow2 = ({item, onDeleteClick, onRevokeClick}: RegisteredClientRow2Props) => {
    const [open, setOpen] = useState(false);

    const scopesText = item.scopes.join(', ');

    return (
        <li
            className={LIST_ROW_CLASS_NAME}
            data-registered-client-id={item.id}
            {...listRowAttributes(`registered-client-${item.id}`)}
        >
            <Collapsible onOpenChange={setOpen} open={open}>
                <div
                    className={twMerge(
                        'transition-colors',
                        open
                            ? 'bg-surface-neutral-secondary/20 dark:bg-surface-neutral-secondary/15'
                            : 'hover:bg-surface-neutral-primary-hover'
                    )}
                >
                    <div
                        className={twMerge(
                            REGISTERED_CLIENT_ROW_GRID_CLASS_NAME,
                            LIST_ROW_CONTENT_CLASS_NAME,
                            'cursor-pointer'
                        )}
                        onClick={(event) => {
                            if (isCollapsibleRowClick(event, INTERACTIVE_SELECTORS)) {
                                setOpen(!open);
                            }
                        }}
                        role="presentation"
                    >
                        <div className={REGISTERED_CLIENT_ROW_AREA_CLASS_NAMES.expand}>
                            <ListItemExpandButton className="mr-0" label={`Show grants for ${item.name}`} />
                        </div>

                        <div className={REGISTERED_CLIENT_ROW_AREA_CLASS_NAMES.name}>
                            <span className="min-w-0 truncate text-sm font-medium">{item.name}</span>
                        </div>

                        <div
                            className={twMerge(
                                REGISTERED_CLIENT_ROW_AREA_CLASS_NAMES.clientId,
                                'truncate font-mono text-xs text-content-neutral-secondary'
                            )}
                            title={item.clientId}
                        >
                            {item.clientId}
                        </div>

                        <div
                            className={twMerge(
                                REGISTERED_CLIENT_ROW_AREA_CLASS_NAMES.scopes,
                                'truncate text-sm text-content-neutral-secondary'
                            )}
                            title={scopesText}
                        >
                            {scopesText}
                        </div>

                        <ListDateCell
                            className={REGISTERED_CLIENT_ROW_AREA_CLASS_NAMES.issued}
                            date={item.issuedDate}
                            label="Issued"
                        />

                        <div
                            className={twMerge(
                                REGISTERED_CLIENT_ROW_AREA_CLASS_NAMES.grants,
                                'text-sm whitespace-nowrap text-content-neutral-secondary tabular-nums'
                            )}
                        >
                            {formatUserCount(item.grantCount)}
                        </div>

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
                                            onClick={() => onDeleteClick(item)}
                                            variant="destructive"
                                        />
                                    ) : (
                                        <DropdownMenuItem
                                            icon={<UserXIcon />}
                                            label="Revoke all grants"
                                            onClick={() => onRevokeClick(item)}
                                            variant="destructive"
                                        />
                                    )}
                                </DropdownMenuContent>
                            </DropdownMenu>
                        </div>
                    </div>

                    <CollapsibleContent className="pr-3 pb-3 pl-12">
                        <div className="overflow-hidden rounded-md border border-stroke-neutral-secondary bg-background">
                            <RegisteredClientGrantsTable registeredClientId={item.id} />
                        </div>
                    </CollapsibleContent>
                </div>
            </Collapsible>
        </li>
    );
};

export default RegisteredClientRow2;
