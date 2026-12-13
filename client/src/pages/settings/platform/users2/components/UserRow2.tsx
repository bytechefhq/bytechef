import Badge from '@/components/Badge/Badge';
import Button from '@/components/Button/Button';
import {
    DropdownMenu,
    DropdownMenuContent,
    DropdownMenuItem,
    DropdownMenuSeparator,
    DropdownMenuTrigger,
} from '@/components/DropdownMenu/DropdownMenu';
import {
    LIST_ROW_CLASS_NAME,
    LIST_ROW_CONTENT_CLASS_NAME,
    LIST_ROW_HOVER_CLASS_NAME,
    LIST_ROW_NAME_BUTTON_CLASS_NAME,
    listRowAttributes,
} from '@/shared/components/list2/ListTable';
import isCollapsibleRowClick from '@/shared/components/mcp-server/utils/isCollapsibleRowClick';
import {EllipsisVerticalIcon, PencilIcon, Trash2Icon} from 'lucide-react';
import {twMerge} from 'tailwind-merge';

import {
    USER_ROW_AREA_CLASS_NAMES,
    USER_ROW_GRID_CLASS_NAME,
    type UserType,
    getUserDisplayName,
    getUserFullName,
    getUserRoleLabel,
} from './userRowGrid';

interface UserRow2Props {
    onDelete: (login: string | null) => void;
    onEdit?: (login: string) => void;
    user: UserType;
}

const UserRow2 = ({onDelete, onEdit, user}: UserRow2Props) => {
    const displayName = getUserDisplayName(user);
    const fullName = getUserFullName(user);
    const roleLabel = getUserRoleLabel(user);

    const handleEditClick = onEdit ? () => onEdit(user.login ?? '') : undefined;

    return (
        <li className={LIST_ROW_CLASS_NAME} {...listRowAttributes(`user-${user.id ?? user.login}`)}>
            <div
                className={twMerge(
                    USER_ROW_GRID_CLASS_NAME,
                    LIST_ROW_CONTENT_CLASS_NAME,
                    handleEditClick && LIST_ROW_HOVER_CLASS_NAME
                )}
                onClick={(event) => {
                    if (handleEditClick && isCollapsibleRowClick(event)) {
                        handleEditClick();
                    }
                }}
                role="presentation"
            >
                <div className={USER_ROW_AREA_CLASS_NAMES.name}>
                    {handleEditClick ? (
                        <button className={LIST_ROW_NAME_BUTTON_CLASS_NAME} onClick={handleEditClick} type="button">
                            {displayName}
                        </button>
                    ) : (
                        <span className="truncate text-sm font-medium">{displayName}</span>
                    )}

                    {fullName && user.email && (
                        <span className="truncate text-sm text-content-neutral-secondary" title={user.email}>
                            {user.email}
                        </span>
                    )}
                </div>

                <div className={USER_ROW_AREA_CLASS_NAMES.external}>
                    <span className="truncate text-sm text-content-neutral-secondary" title={user.externalId ?? ''}>
                        {user.externalId || '-'}
                    </span>
                </div>

                <div className={USER_ROW_AREA_CLASS_NAMES.role}>
                    <span className="truncate text-sm text-content-neutral-secondary">{roleLabel}</span>
                </div>

                <div className={USER_ROW_AREA_CLASS_NAMES.status}>
                    {user.activated ? (
                        <Badge label="Active" styleType="success-outline" />
                    ) : (
                        <Badge label="Pending" styleType="warning-outline" />
                    )}
                </div>

                <div className={USER_ROW_AREA_CLASS_NAMES.menu} data-interactive>
                    <DropdownMenu>
                        <DropdownMenuTrigger asChild>
                            <Button
                                aria-label={`More actions for ${displayName}`}
                                icon={<EllipsisVerticalIcon />}
                                size="icon"
                                variant="ghost"
                            />
                        </DropdownMenuTrigger>

                        <DropdownMenuContent align="end">
                            {handleEditClick && (
                                <>
                                    <DropdownMenuItem
                                        icon={<PencilIcon />}
                                        label="Edit Role"
                                        onClick={handleEditClick}
                                    />

                                    <DropdownMenuSeparator />
                                </>
                            )}

                            <DropdownMenuItem
                                icon={<Trash2Icon />}
                                label="Delete"
                                onClick={() => onDelete(user.login ?? null)}
                                variant="destructive"
                            />
                        </DropdownMenuContent>
                    </DropdownMenu>
                </div>
            </div>
        </li>
    );
};

export default UserRow2;
