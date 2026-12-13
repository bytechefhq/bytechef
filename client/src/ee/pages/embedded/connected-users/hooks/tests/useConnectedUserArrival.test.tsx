import useConnectedUserSheetStore from '@/ee/pages/embedded/connected-users/stores/useConnectedUserSheetStore';
import {renderHook} from '@testing-library/react';
import {ReactNode} from 'react';
import {MemoryRouter, useLocation} from 'react-router-dom';
import {beforeEach, describe, expect, it} from 'vitest';

import {useConnectedUserArrival} from '../useConnectedUserArrival';

const createWrapper =
    (initialEntry: string) =>
    ({children}: {children: ReactNode}) => <MemoryRouter initialEntries={[initialEntry]}>{children}</MemoryRouter>;

const renderArrival = (initialEntry: string) =>
    renderHook(
        () => {
            useConnectedUserArrival();

            return useLocation();
        },
        {wrapper: createWrapper(initialEntry)}
    );

describe('useConnectedUserArrival', () => {
    beforeEach(() => {
        useConnectedUserSheetStore.setState({connectedUserId: 0, connectedUserSheetOpen: false});
    });

    it('opens the sheet of the requested connected user and drops the parameter', () => {
        const {result} = renderArrival('/embedded/connected-users?connectedUserId=42&search=acme');

        expect(useConnectedUserSheetStore.getState().connectedUserId).toBe(42);
        expect(useConnectedUserSheetStore.getState().connectedUserSheetOpen).toBe(true);
        expect(result.current.search).toBe('?search=acme');
    });

    it('leaves the sheet closed without a requested connected user', () => {
        renderArrival('/embedded/connected-users?search=acme');

        expect(useConnectedUserSheetStore.getState().connectedUserSheetOpen).toBe(false);
    });

    it('ignores a connected user id that is not a positive integer', () => {
        const {result} = renderArrival('/embedded/connected-users?connectedUserId=abc');

        expect(useConnectedUserSheetStore.getState().connectedUserSheetOpen).toBe(false);
        expect(result.current.search).toBe('?connectedUserId=abc');
    });
});
