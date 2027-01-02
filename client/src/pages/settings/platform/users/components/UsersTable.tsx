import Button from '@/components/Button/Button';
import {Table, TableBody, TableCell, TableHead, TableHeader, TableRow} from '@/components/ui/table';
import UsersTableSkeleton from '@/pages/settings/platform/users/components/UsersTableSkeleton';
import useActivateUser from '@/pages/settings/platform/users/components/hooks/useActivateUser';
import useDeactivateUserAlertDialog from '@/pages/settings/platform/users/components/hooks/useDeactivateUserAlertDialog';
import useDeleteUserAlertDialog from '@/pages/settings/platform/users/components/hooks/useDeleteUserAlertDialog';
import useEditUserDialog from '@/pages/settings/platform/users/components/hooks/useEditUserDialog';
import {USER_STATUS_LABELS, getUserStatus} from '@/pages/settings/platform/users/utils/userStatus';
import useCeEdition from '@/shared/edition/useCeEdition';
import {getRoleLabel} from '@/shared/util/role-utils';
import {EditIcon, Trash2Icon, UserCheckIcon, UserXIcon} from 'lucide-react';

import useUsersTable from './hooks/useUsersTable';

interface UsersTableProps {
    pageNumber: number;
}

const UsersTable = ({pageNumber}: UsersTableProps) => {
    const {error, isLoading, users} = useUsersTable({pageNumber});
    const {handleActivate, isPending: activatePending} = useActivateUser();
    const {handleOpen: handleOpenDeactivate} = useDeactivateUserAlertDialog();
    const {handleOpen: handleOpenDelete} = useDeleteUserAlertDialog();
    const {handleOpen: handleOpenEdit} = useEditUserDialog();
    const ceEdition = useCeEdition();

    if (error) {
        return <div className="text-destructive">Error: {(error as Error).message}</div>;
    }

    return (
        <Table>
            <TableHeader>
                <TableRow className="border-b-border/50">
                    <TableHead className="sticky top-0 z-10 bg-surface-neutral-primary p-3 text-left text-xs font-medium tracking-wide text-content-neutral-secondary uppercase">
                        Email
                    </TableHead>

                    <TableHead className="sticky top-0 z-10 bg-surface-neutral-primary p-3 text-left text-xs font-medium tracking-wide text-content-neutral-secondary uppercase">
                        Name
                    </TableHead>

                    <TableHead className="sticky top-0 z-10 bg-surface-neutral-primary p-3 text-left text-xs font-medium tracking-wide text-content-neutral-secondary uppercase">
                        External ID
                    </TableHead>

                    <TableHead className="sticky top-0 z-10 bg-surface-neutral-primary p-3 text-left text-xs font-medium tracking-wide text-content-neutral-secondary uppercase">
                        Role
                    </TableHead>

                    <TableHead className="sticky top-0 z-10 bg-surface-neutral-primary p-3 text-left text-xs font-medium tracking-wide text-content-neutral-secondary uppercase">
                        Status
                    </TableHead>

                    <TableHead className="sticky top-0 z-10 bg-surface-neutral-primary p-3 text-left text-xs font-medium tracking-wide text-content-neutral-secondary uppercase"></TableHead>
                </TableRow>
            </TableHeader>

            <TableBody>
                {isLoading ? (
                    <UsersTableSkeleton />
                ) : (
                    <>
                        {users.map((user) => (
                            <TableRow className="cursor-pointer border-b-border/50" key={user?.id ?? user?.login}>
                                <TableCell className="whitespace-nowrap">{user?.email}</TableCell>

                                <TableCell className="whitespace-nowrap">
                                    {[user?.firstName, user?.lastName].filter(Boolean).join(' ')}
                                </TableCell>

                                <TableCell className="whitespace-nowrap">{user?.externalId || '—'}</TableCell>

                                <TableCell className="whitespace-nowrap">
                                    {user?.authorities?.[0] ? getRoleLabel(user.authorities[0]) : ''}
                                </TableCell>

                                <TableCell className="whitespace-nowrap">
                                    {USER_STATUS_LABELS[getUserStatus(user ?? {})]}
                                </TableCell>

                                <TableCell className="flex justify-end whitespace-nowrap">
                                    {!ceEdition && (
                                        <Button
                                            icon={<EditIcon className="size-4" />}
                                            onClick={() => handleOpenEdit(user?.login ?? '')}
                                            size="icon"
                                            variant="ghost"
                                        />
                                    )}

                                    {getUserStatus(user ?? {}) === 'active' && (
                                        <Button
                                            aria-label={`Deactivate ${user?.email}`}
                                            icon={<UserXIcon className="size-4" />}
                                            onClick={() => handleOpenDeactivate(user?.login ?? null)}
                                            size="icon"
                                            variant="ghost"
                                        />
                                    )}

                                    {getUserStatus(user ?? {}) === 'deactivated' && (
                                        <Button
                                            aria-label={`Activate ${user?.email}`}
                                            disabled={activatePending}
                                            icon={<UserCheckIcon className="size-4" />}
                                            onClick={() => handleActivate(user?.login ?? '')}
                                            size="icon"
                                            variant="ghost"
                                        />
                                    )}

                                    <Button
                                        icon={<Trash2Icon className="size-4 text-destructive" />}
                                        onClick={() => handleOpenDelete(user?.login ?? null)}
                                        size="icon"
                                        variant="ghost"
                                    />
                                </TableCell>
                            </TableRow>
                        ))}

                        {users.length === 0 && (
                            <TableRow>
                                <TableCell className="px-4 py-6 text-center text-muted-foreground" colSpan={6}>
                                    No users found.
                                </TableCell>
                            </TableRow>
                        )}
                    </>
                )}
            </TableBody>
        </Table>
    );
};

export default UsersTable;
