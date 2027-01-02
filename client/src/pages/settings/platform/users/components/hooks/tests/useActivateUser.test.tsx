import {act, renderHook} from '@testing-library/react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import useActivateUser from '../useActivateUser';

const hoisted = vi.hoisted(() => ({
    activateUserMutate: vi.fn(),
    invalidateQueries: vi.fn(),
    refused: false,
}));

vi.mock('@/shared/middleware/graphql', () => ({
    useActivateUserMutation: (options: {onSettled?: () => void; onSuccess?: () => void}) => ({
        isPending: false,
        mutate: (variables: unknown) => {
            hoisted.activateUserMutate(variables);

            if (!hoisted.refused) {
                options.onSuccess?.();
            }

            options.onSettled?.();
        },
    }),
}));

vi.mock('@tanstack/react-query', () => ({
    useQueryClient: () => ({invalidateQueries: hoisted.invalidateQueries}),
}));

describe('useActivateUser', () => {
    beforeEach(() => {
        vi.clearAllMocks();

        hoisted.refused = false;
    });

    it('activates the user and reloads the users', () => {
        const {result} = renderHook(() => useActivateUser());

        act(() => {
            result.current.handleActivate('adam');
        });

        expect(hoisted.activateUserMutate).toHaveBeenCalledWith({login: 'adam'});
        expect(hoisted.invalidateQueries).toHaveBeenCalledWith({queryKey: ['users']});
    });

    it('reloads the users when the server refuses', () => {
        hoisted.refused = true;

        const {result} = renderHook(() => useActivateUser());

        act(() => {
            result.current.handleActivate('adam');
        });

        expect(hoisted.invalidateQueries).toHaveBeenCalledWith({queryKey: ['users']});
    });
});
