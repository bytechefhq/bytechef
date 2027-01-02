import {act, renderHook} from '@testing-library/react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import useDeactivateUserAlertDialog from '../useDeactivateUserAlertDialog';

const hoisted = vi.hoisted(() => {
    return {
        deactivateUserMutate: vi.fn(),
        invalidateQueries: vi.fn(),
        refused: false,
        storeState: {
            clearLoginToDeactivate: vi.fn(),
            loginToDeactivate: null as string | null,
            setLoginToDeactivate: vi.fn(),
        },
    };
});

vi.mock('@/pages/settings/platform/users/stores/useDeactivateUserDialogStore', () => ({
    useDeactivateUserDialogStore: vi.fn(() => {
        return {
            clearLoginToDeactivate: () => {
                hoisted.storeState.loginToDeactivate = null;
                hoisted.storeState.clearLoginToDeactivate();
            },
            loginToDeactivate: hoisted.storeState.loginToDeactivate,
            setLoginToDeactivate: (login: string | null) => {
                hoisted.storeState.loginToDeactivate = login;
                hoisted.storeState.setLoginToDeactivate(login);
            },
        };
    }),
}));

vi.mock('@/shared/middleware/graphql', () => ({
    useDeactivateUserMutation: vi.fn((options: {onSettled?: () => void; onSuccess?: () => void}) => ({
        mutate: (vars: unknown) => {
            hoisted.deactivateUserMutate(vars);

            if (!hoisted.refused) {
                options.onSuccess?.();
            }

            options.onSettled?.();
        },
    })),
}));

vi.mock('@tanstack/react-query', () => ({
    useQueryClient: vi.fn(() => ({
        invalidateQueries: hoisted.invalidateQueries,
    })),
}));

describe('useDeactivateUserAlertDialog', () => {
    beforeEach(() => {
        vi.clearAllMocks();
        hoisted.refused = false;
        hoisted.storeState.loginToDeactivate = null;
    });

    describe('initial state', () => {
        it('returns initial state as closed', () => {
            const {result} = renderHook(() => useDeactivateUserAlertDialog());

            expect(result.current.open).toBe(false);
        });
    });

    describe('open dialog', () => {
        it('opens dialog with login', () => {
            const {rerender, result} = renderHook(() => useDeactivateUserAlertDialog());

            act(() => {
                result.current.handleOpen('admin');
            });

            rerender();

            expect(result.current.open).toBe(true);
        });

        it('opens dialog with null login', () => {
            const {rerender, result} = renderHook(() => useDeactivateUserAlertDialog());

            act(() => {
                result.current.handleOpen(null);
            });

            rerender();

            expect(result.current.open).toBe(false);
        });
    });

    describe('close dialog', () => {
        it('closes dialog', () => {
            hoisted.storeState.loginToDeactivate = 'admin';
            const {rerender, result} = renderHook(() => useDeactivateUserAlertDialog());

            act(() => {
                result.current.handleClose();
            });

            rerender();

            expect(result.current.open).toBe(false);
        });
    });

    describe('handle deactivate', () => {
        it('calls deactivate mutation with correct login', () => {
            hoisted.storeState.loginToDeactivate = 'admin';
            const {result} = renderHook(() => useDeactivateUserAlertDialog());

            act(() => {
                result.current.handleDeactivate();
            });

            expect(hoisted.deactivateUserMutate).toHaveBeenCalledWith({login: 'admin'});
        });

        it('does not call deactivate mutation when loginToDeactivate is null', () => {
            const {result} = renderHook(() => useDeactivateUserAlertDialog());

            act(() => {
                result.current.handleDeactivate();
            });

            expect(hoisted.deactivateUserMutate).not.toHaveBeenCalled();
        });

        it('closes dialog after successful deactivation', () => {
            hoisted.storeState.loginToDeactivate = 'admin';
            const {rerender, result} = renderHook(() => useDeactivateUserAlertDialog());

            act(() => {
                result.current.handleDeactivate();
            });

            rerender();

            expect(result.current.open).toBe(false);
            expect(hoisted.invalidateQueries).toHaveBeenCalledWith({queryKey: ['users']});
        });

        it('stays open and reloads the users when the server refuses', () => {
            hoisted.refused = true;
            hoisted.storeState.loginToDeactivate = 'admin';
            const {rerender, result} = renderHook(() => useDeactivateUserAlertDialog());

            act(() => {
                result.current.handleDeactivate();
            });

            rerender();

            expect(result.current.open).toBe(true);
            expect(hoisted.invalidateQueries).toHaveBeenCalledWith({queryKey: ['users']});
        });
    });
});
