import {useAccountStore} from '@/pages/account/settings/stores/useAccountStore';
import {authenticationStore} from '@/shared/stores/useAuthenticationStore';
import {render, resetAll, screen, userEvent, waitFor, windowResizeObserver} from '@/shared/util/test-utils';
import {act} from 'react';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import AccountProfileDetails from '../AccountProfileDetails';

const hoisted = vi.hoisted(() => ({
    updateAccount: vi.fn(),
}));

const MANAGED_TEXT = 'Your identity provider manages this email.';

const setAccount = (emailManaged: boolean) => {
    authenticationStore.setState({
        account: {email: 'jane@acme.com', emailManaged, firstName: 'Jane', lastName: 'Doe'},
    });
};

beforeEach(() => {
    windowResizeObserver();

    useAccountStore.setState({updateAccount: hoisted.updateAccount});
});

afterEach(() => {
    resetAll();
    vi.clearAllMocks();
    vi.unstubAllGlobals();

    authenticationStore.setState({account: undefined});
});

describe('AccountProfileDetails', () => {
    it('should lock the email of a managed user and still save the name', async () => {
        setAccount(true);

        render(<AccountProfileDetails />);

        expect(screen.getByLabelText('Email')).toHaveAttribute('readonly');
        expect(screen.getByText(MANAGED_TEXT)).toBeInTheDocument();

        await userEvent.type(screen.getByLabelText('Email'), 'x');
        await userEvent.clear(screen.getByLabelText('First name'));
        await userEvent.type(screen.getByLabelText('First name'), 'Janet');
        await userEvent.click(screen.getByRole('button', {name: 'Save'}));

        await waitFor(() => {
            expect(hoisted.updateAccount).toHaveBeenCalledWith(
                expect.objectContaining({email: 'jane@acme.com', firstName: 'Janet'})
            );
        });
    });

    it('should show the current email again and the waiting one after a save', async () => {
        setAccount(false);

        const account = {
            activated: true,
            email: 'jane@acme.com',
            firstName: 'Jane',
            lastName: 'Doe',
            pendingEmail: 'new@acme.com',
        };

        vi.stubGlobal('fetch', vi.fn().mockResolvedValue({json: () => Promise.resolve(account), status: 200}));

        render(<AccountProfileDetails />);

        expect(screen.queryByText(/Waiting for confirmation/)).not.toBeInTheDocument();

        await userEvent.clear(screen.getByLabelText('Email'));
        await userEvent.type(screen.getByLabelText('Email'), 'new@acme.com');

        act(() => useAccountStore.setState({updateSuccess: true}));

        expect(await screen.findByText(/Waiting for confirmation of new@acme.com/)).toBeInTheDocument();
        expect(screen.getByLabelText('Email')).toHaveValue('jane@acme.com');
    });

    it('should keep an email that was confirmed in another tab', async () => {
        setAccount(false);

        const account = {activated: true, email: 'new@acme.com', firstName: 'Jane', lastName: 'Doe'};

        vi.stubGlobal('fetch', vi.fn().mockResolvedValue({json: () => Promise.resolve(account), status: 200}));

        render(<AccountProfileDetails />);

        await userEvent.clear(screen.getByLabelText('First name'));
        await userEvent.type(screen.getByLabelText('First name'), 'Janet');
        await userEvent.click(screen.getByRole('button', {name: 'Save'}));

        await waitFor(() => {
            expect(hoisted.updateAccount).toHaveBeenCalledWith(
                expect.objectContaining({email: 'new@acme.com', firstName: 'Janet'})
            );
        });
    });

    it('should let other users change their email', () => {
        setAccount(false);

        render(<AccountProfileDetails />);

        expect(screen.getByLabelText('Email')).not.toHaveAttribute('readonly');
        expect(screen.queryByText(MANAGED_TEXT)).not.toBeInTheDocument();
    });
});
