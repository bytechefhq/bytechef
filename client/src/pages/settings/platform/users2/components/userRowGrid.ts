import {USER_STATUS_LABELS, type UserStatusType, getUserStatus} from '@/pages/settings/platform/users/utils/userStatus';
import {type ListSortI, type SortDirectionType, nameCollator} from '@/shared/components/list2/listSort';
import {getRoleLabel} from '@/shared/util/role-utils';

import type useUsersTable from '@/pages/settings/platform/users/components/hooks/useUsersTable';

export type UserType = NonNullable<ReturnType<typeof useUsersTable>['users'][number]>;

export type UserSortKeyType = 'email' | 'name' | 'role';

export type UserStatusFilterType = 'all' | UserStatusType;

export const USER_SORT_KEYS: UserSortKeyType[] = ['name', 'email', 'role'];

export const USER_SORT_KEY_LABELS: Record<UserSortKeyType, string> = {
    email: 'Email',
    name: 'Name',
    role: 'Role',
};

export const DEFAULT_USER_SORT_DIRECTIONS: Record<UserSortKeyType, SortDirectionType> = {
    email: 'asc',
    name: 'asc',
    role: 'asc',
};

export const DEFAULT_USER_SORT: ListSortI<UserSortKeyType> = {direction: 'asc', key: 'name'};

export const USER_STATUS_FILTERS: UserStatusFilterType[] = ['all', 'active', 'pending', 'deactivated'];

export const USER_STATUS_FILTER_LABELS: Record<UserStatusFilterType, string> = {
    ...USER_STATUS_LABELS,
    all: 'All',
};

export const getUserSortDirectionLabel = (sortKey: UserSortKeyType, direction: SortDirectionType) =>
    direction === 'asc' ? 'A to Z' : 'Z to A';

export const getUserFullName = (user: UserType) => [user.firstName, user.lastName].filter(Boolean).join(' ');

export const getUserDisplayName = (user: UserType) => getUserFullName(user) || user.email || user.login || '';

export const getUserRoleLabel = (user: UserType) => (user.authorities?.[0] ? getRoleLabel(user.authorities[0]) : '');

export const matchesUserStatusFilter = (user: UserType, statusFilter: UserStatusFilterType) =>
    statusFilter === 'all' || getUserStatus(user) === statusFilter;

export const matchesUserSearch = (user: UserType, normalizedSearchText: string) =>
    [getUserFullName(user), user.email, user.login, user.externalId].some((value) =>
        value?.toLowerCase().includes(normalizedSearchText)
    );

const getUserSortValue = (user: UserType, sortKey: UserSortKeyType) => {
    if (sortKey === 'email') {
        return user.email ?? '';
    }

    if (sortKey === 'role') {
        return getUserRoleLabel(user);
    }

    return getUserDisplayName(user);
};

export const compareUsers = (firstUser: UserType, secondUser: UserType, sort: ListSortI<UserSortKeyType>) => {
    const order =
        nameCollator.compare(getUserSortValue(firstUser, sort.key), getUserSortValue(secondUser, sort.key)) ||
        nameCollator.compare(getUserDisplayName(firstUser), getUserDisplayName(secondUser));

    return sort.direction === 'asc' ? order : -order;
};

export const USER_ROW_GRID_CLASS_NAME = [
    'grid grid-cols-[minmax(0,1fr)_auto_2.25rem] items-center gap-x-3 gap-y-1 px-3',
    '[grid-template-areas:"name_name_menu"_"role_status_."]',
    '@4xl/list2:grid-cols-[minmax(0,1fr)_12rem_9rem_6rem_2.25rem] @4xl/list2:[grid-template-areas:"name_external_role_status_menu"]',
].join(' ');

export const USER_ROW_AREA_CLASS_NAMES = {
    external: '[grid-area:external] hidden min-w-0 items-center @4xl/list2:flex',
    menu: '[grid-area:menu]',
    name: '[grid-area:name] flex min-w-0 flex-col',
    role: '[grid-area:role] flex min-w-0 items-center',
    status: '[grid-area:status] flex items-center justify-self-end @4xl/list2:justify-self-start',
};
