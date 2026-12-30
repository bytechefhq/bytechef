import {useAccountStore} from '@/pages/account/settings/stores/useAccountStore';
import {authenticationStore} from '@/shared/stores/useAuthenticationStore';
import {render, resetAll, screen, userEvent, waitFor, windowResizeObserver} from '@/shared/util/test-utils';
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

    it('should let other users change their email', () => {
        setAccount(false);

        render(<AccountProfileDetails />);

        expect(screen.getByLabelText('Email')).not.toHaveAttribute('readonly');
        expect(screen.queryByText(MANAGED_TEXT)).not.toBeInTheDocument();
    });
});
