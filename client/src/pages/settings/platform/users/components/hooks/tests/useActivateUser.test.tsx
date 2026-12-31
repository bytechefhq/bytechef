import {act, renderHook} from '@testing-library/react';
import {describe, expect, it, vi} from 'vitest';

import useActivateUser from '../useActivateUser';

const hoisted = vi.hoisted(() => ({
    activateUserMutate: vi.fn(),
    invalidateQueries: vi.fn(),
}));

vi.mock('@/shared/middleware/graphql', () => ({
    useActivateUserMutation: (options: {onSuccess: () => void}) => ({
        isPending: false,
        mutate: (variables: unknown) => {
            hoisted.activateUserMutate(variables);
            options.onSuccess();
        },
    }),
}));

vi.mock('@tanstack/react-query', () => ({
    useQueryClient: () => ({invalidateQueries: hoisted.invalidateQueries}),
}));

describe('useActivateUser', () => {
    it('activates the user and reloads the users', () => {
        const {result} = renderHook(() => useActivateUser());

        act(() => {
            result.current.handleActivate('adam');
        });

        expect(hoisted.activateUserMutate).toHaveBeenCalledWith({login: 'adam'});
        expect(hoisted.invalidateQueries).toHaveBeenCalledWith({queryKey: ['users']});
    });
});
