import {act, render, screen} from '@testing-library/react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import {ConnectPage} from './connect';

const {openDialog, useConnectDialog} = vi.hoisted(() => ({openDialog: vi.fn(), useConnectDialog: vi.fn()}));

vi.mock('@bytechef/embedded', () => ({useConnectDialog}));

const createToken = () => {
    const payload = {environmentId: 2, exp: Math.floor(Date.now() / 1000) + 600, integrationId: 12};

    return `header.${btoa(JSON.stringify(payload))}.signature`;
};

const openLink = (search: string) => {
    vi.stubGlobal('location', {...window.location, origin: 'http://localhost:3000', search});
};

const lastDialogProps = () => useConnectDialog.mock.calls[useConnectDialog.mock.calls.length - 1][0];

describe('ConnectPage', () => {
    beforeEach(() => {
        openDialog.mockReset();
        useConnectDialog.mockReset().mockReturnValue({closeDialog: vi.fn(), openDialog});
    });

    afterEach(() => {
        vi.unstubAllGlobals();
    });

    it('opens the existing connection for an ordinary link', () => {
        openLink(`?token=${createToken()}`);

        render(<ConnectPage />);

        expect(openDialog).toHaveBeenCalledTimes(1);
        expect(lastDialogProps().newConnection).toBe(false);
        expect(lastDialogProps().integrationInstanceId).toBeUndefined();
    });

    it('starts a new connection for a link that asks for another account', () => {
        openLink(`?token=${createToken()}&newConnection=true`);

        render(<ConnectPage />);

        expect(lastDialogProps().newConnection).toBe(true);
    });

    it('manages the account it connected when opened again, instead of adding one more', () => {
        openLink(`?token=${createToken()}&newConnection=true`);

        render(<ConnectPage />);

        act(() => lastDialogProps().onConnected(43, 430));
        act(() => lastDialogProps().onClose());
        act(() => screen.getByRole('button', {name: 'Manage connection again'}).click());

        expect(openDialog).toHaveBeenCalledTimes(2);
        expect(lastDialogProps().newConnection).toBe(false);
        expect(lastDialogProps().integrationInstanceId).toBe('43');
    });

    it('still offers another account when the dialog was closed before connecting', () => {
        openLink(`?token=${createToken()}&newConnection=true`);

        render(<ConnectPage />);

        act(() => lastDialogProps().onClose());
        act(() => screen.getByRole('button', {name: 'Manage connection again'}).click());

        expect(lastDialogProps().newConnection).toBe(true);
    });
});
