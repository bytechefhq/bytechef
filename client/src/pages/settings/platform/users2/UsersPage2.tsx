import Button from '@/components/Button/Button';
import EmptyState from '@/components/EmptyState/EmptyState';
import DeactivateUserAlertDialog from '@/pages/settings/platform/users/components/DeactivateUserAlertDialog';
import DeleteUserAlertDialog from '@/pages/settings/platform/users/components/DeleteUserAlertDialog';
import EditUserDialog from '@/pages/settings/platform/users/components/EditUserDialog';
import InviteUserDialog from '@/pages/settings/platform/users/components/InviteUserDialog';
import useActivateUser from '@/pages/settings/platform/users/components/hooks/useActivateUser';
import useDeactivateUserAlertDialog from '@/pages/settings/platform/users/components/hooks/useDeactivateUserAlertDialog';
import useDeleteUserAlertDialog from '@/pages/settings/platform/users/components/hooks/useDeleteUserAlertDialog';
import useEditUserDialog from '@/pages/settings/platform/users/components/hooks/useEditUserDialog';
import useInviteUserDialog from '@/pages/settings/platform/users/components/hooks/useInviteUserDialog';
import useUsersTable from '@/pages/settings/platform/users/components/hooks/useUsersTable';
import {USERS_DOCUMENTATION_URL} from '@/pages/settings/settingsDocumentationUrls';
import ListFooter from '@/shared/components/list2/ListFooter';
import ListHeaderSkeleton from '@/shared/components/list2/ListHeaderSkeleton';
import ListPageTitle from '@/shared/components/list2/ListPageTitle';
import ListPagination from '@/shared/components/list2/ListPagination';
import ListTable from '@/shared/components/list2/ListTable';
import ListToolbar, {LIST_BODY_CLASS_NAME, LIST_CONTAINER_CLASS_NAME} from '@/shared/components/list2/ListToolbar';
import {parseListFilter} from '@/shared/components/list2/listSort';
import {useListControls} from '@/shared/components/list2/useListControls';
import {useListSearchParams} from '@/shared/components/list2/useListSearchParams';
import useCeEdition from '@/shared/edition/useCeEdition';
import Header from '@/shared/layout/Header';
import LayoutContainer from '@/shared/layout/LayoutContainer';
import {AlertTriangleIcon, UsersIcon} from 'lucide-react';
import {useMemo, useState} from 'react';
import {twMerge} from 'tailwind-merge';

import UserListSkeleton, {UserListColumnHeader} from './components/UserListSkeleton';
import UserRow2 from './components/UserRow2';
import {
    DEFAULT_USER_SORT,
    DEFAULT_USER_SORT_DIRECTIONS,
    USER_SORT_KEYS,
    USER_SORT_KEY_LABELS,
    USER_STATUS_FILTERS,
    USER_STATUS_FILTER_LABELS,
    type UserStatusFilterType,
    type UserType,
    compareUsers,
    getUserSortDirectionLabel,
    matchesUserSearch,
    matchesUserStatusFilter,
} from './components/userRowGrid';

const UsersPage2 = () => {
    const [pageNumber, setPageNumber] = useState(0);

    const ceEdition = useCeEdition();

    const {error, isLoading, pageSize, totalElements, totalPages, users} = useUsersTable({pageNumber});
    const {handleActivate} = useActivateUser();
    const {handleOpen: handleOpenDeactivate} = useDeactivateUserAlertDialog();
    const {handleOpen: handleOpenDelete} = useDeleteUserAlertDialog();
    const {handleOpen: handleOpenEdit} = useEditUserDialog();
    const {handleOpen: handleOpenInvite} = useInviteUserDialog();

    const loadedUsers = useMemo(() => users.filter((user): user is UserType => user != null), [users]);

    const {searchParams, updateListSearchParams} = useListSearchParams(loadedUsers.length);

    const statusFilter = parseListFilter<UserStatusFilterType>(searchParams.get('status'), USER_STATUS_FILTERS, 'all');

    const statusFilteredUsers = useMemo(
        () => loadedUsers.filter((user) => matchesUserStatusFilter(user, statusFilter)),
        [loadedUsers, statusFilter]
    );

    const {
        handleColumnSortClick,
        handleSearchTextChange,
        handleSortChange,
        listSearchText,
        searchInputRef,
        searchText,
        sort,
        visibleItems: visibleUsers,
    } = useListControls({
        compareItems: compareUsers,
        defaultSort: DEFAULT_USER_SORT,
        defaultSortDirections: DEFAULT_USER_SORT_DIRECTIONS,
        items: statusFilteredUsers,
        matchesSearch: matchesUserSearch,
        sortKeys: USER_SORT_KEYS,
    });

    const statusCounts = useMemo(
        () => ({
            active: loadedUsers.filter((user) => matchesUserStatusFilter(user, 'active')).length,
            all: totalElements,
            deactivated: loadedUsers.filter((user) => matchesUserStatusFilter(user, 'deactivated')).length,
            pending: loadedUsers.filter((user) => matchesUserStatusFilter(user, 'pending')).length,
        }),
        [loadedUsers, totalElements]
    );

    const isFirstRun = !isLoading && !error && totalElements === 0;
    const showList = !isLoading && !error && totalElements > 0;

    let titleCount: number | undefined;

    if (showList) {
        titleCount = statusFilter === 'all' ? totalElements : statusFilteredUsers.length;
    }

    const handleStatusFilterChange = (filter: UserStatusFilterType) =>
        updateListSearchParams({status: filter === 'all' ? undefined : filter});

    const handleClearSearch = () => {
        handleSearchTextChange('');

        updateListSearchParams({status: undefined});
    };

    let header = (
        <Header
            centerTitle
            description="Invite people and manage their access."
            position="main"
            right={
                <div className="flex items-center gap-2">
                    {showList && (
                        <ListToolbar
                            counts={statusCounts}
                            defaultSortDirections={DEFAULT_USER_SORT_DIRECTIONS}
                            filterLabels={USER_STATUS_FILTER_LABELS}
                            filters={USER_STATUS_FILTERS}
                            onFilterChange={handleStatusFilterChange}
                            onSearchTextChange={handleSearchTextChange}
                            onSortChange={handleSortChange}
                            searchInputRef={searchInputRef}
                            searchLabel="Search users"
                            searchPlaceholder="Search users"
                            searchText={searchText}
                            sort={sort}
                            sortDirectionLabel={getUserSortDirectionLabel}
                            sortKeyLabels={USER_SORT_KEY_LABELS}
                            sortKeys={USER_SORT_KEYS}
                            statusFilter={statusFilter}
                        />
                    )}

                    {!isFirstRun && <Button label="Invite User" onClick={handleOpenInvite} />}
                </div>
            }
            title={<ListPageTitle count={titleCount} plural="users" singular="user" title="Users" />}
        />
    );

    if (isLoading) {
        header = <ListHeaderSkeleton />;
    }

    const listContent = (
        <ListTable
            columnHeader={<UserListColumnHeader onColumnSortClick={handleColumnSortClick} sort={sort} />}
            itemCount={visibleUsers.length}
            label="Users"
            listSearchText={listSearchText}
            onClearSearch={handleClearSearch}
            pluralLabel="users"
        >
            {visibleUsers.map((user) => (
                <UserRow2
                    key={user.id ?? user.login}
                    onActivate={handleActivate}
                    onDeactivate={handleOpenDeactivate}
                    onDelete={handleOpenDelete}
                    onEdit={ceEdition ? undefined : handleOpenEdit}
                    user={user}
                />
            ))}
        </ListTable>
    );

    let content = listContent;

    if (isLoading) {
        content = <UserListSkeleton />;
    } else if (error) {
        content = (
            <div
                className={twMerge(
                    LIST_CONTAINER_CLASS_NAME,
                    LIST_BODY_CLASS_NAME,
                    'items-center gap-2 py-12 text-sm text-content-neutral-secondary'
                )}
            >
                <AlertTriangleIcon className="size-6 text-content-destructive-primary" />

                <span>{`Failed to load users: ${(error as Error).message}`}</span>
            </div>
        );
    } else if (isFirstRun) {
        content = (
            <EmptyState
                actions={<Button label="Invite User" onClick={handleOpenInvite} />}
                description="Invite people to give them access to this organization."
                docsLink={{href: USERS_DOCUMENTATION_URL, label: 'How users work'}}
                icon={<UsersIcon />}
                title="No Users"
            />
        );
    }

    const footer = content === listContent && totalPages > 1 && (
        <ListFooter>
            <ListPagination
                label="Users pages"
                onNextPage={() => setPageNumber((currentPageNumber) => currentPageNumber + 1)}
                onPreviousPage={() => setPageNumber((currentPageNumber) => currentPageNumber - 1)}
                page={pageNumber}
                pageSize={pageSize}
                totalElements={totalElements}
                totalPages={totalPages}
            />
        </ListFooter>
    );

    return (
        <LayoutContainer footer={footer} header={header} leftSidebarOpen={false}>
            {content}

            <DeactivateUserAlertDialog />

            <DeleteUserAlertDialog />

            <InviteUserDialog />

            <EditUserDialog />
        </LayoutContainer>
    );
};

export default UsersPage2;
