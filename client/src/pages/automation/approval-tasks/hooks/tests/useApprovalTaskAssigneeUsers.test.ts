import {AUTHORITIES} from '@/shared/constants';
import {authenticationStore} from '@/shared/stores/useAuthenticationStore';
import {renderHook} from '@testing-library/react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {useApprovalTaskAssigneeUsers} from '../useApprovalTaskAssigneeUsers';

import type {UserI} from '@/shared/models/user.model';

const {useUsersQueryMock} = vi.hoisted(() => ({useUsersQueryMock: vi.fn()}));

vi.mock('@/shared/middleware/graphql', () => ({
    useUsersQuery: useUsersQueryMock,
}));

const ACCOUNT = {activated: true, email: 'ana@example.com', id: 7, login: 'ana@example.com'};

const signIn = (authority: string) =>
    authenticationStore.setState({
        account: {...ACCOUNT, authorities: [authority]} as unknown as UserI,
        authenticated: true,
    });

describe('useApprovalTaskAssigneeUsers', () => {
    beforeEach(() => {
        useUsersQueryMock.mockReset();
        useUsersQueryMock.mockReturnValue({data: {users: {content: [{id: '7'}, {id: '8'}]}}});
    });

    afterEach(() => {
        authenticationStore.setState({account: undefined, authenticated: false});
    });

    it('asks for all users only as an administrator', () => {
        signIn(AUTHORITIES.ADMIN);

        const {result: adminResult, unmount} = renderHook(() => useApprovalTaskAssigneeUsers());

        expect(useUsersQueryMock).toHaveBeenLastCalledWith(undefined, {enabled: true});
        expect(adminResult.current).toEqual([{id: '7'}, {id: '8'}]);

        unmount();

        signIn(AUTHORITIES.USER);

        const {result} = renderHook(() => useApprovalTaskAssigneeUsers());

        expect(useUsersQueryMock).toHaveBeenLastCalledWith(undefined, {enabled: false});
        expect(result.current).toMatchObject([ACCOUNT]);
    });

    it('knows nobody before the account is loaded', () => {
        const {result} = renderHook(() => useApprovalTaskAssigneeUsers());

        expect(useUsersQueryMock).toHaveBeenLastCalledWith(undefined, {enabled: false});
        expect(result.current).toBeUndefined();
    });
});
