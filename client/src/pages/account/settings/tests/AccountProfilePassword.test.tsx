import AccountProfilePassword from '@/pages/account/settings/AccountProfilePassword';
import {render, screen, userEvent, waitFor} from '@/shared/util/test-utils';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

const {toastErrorMock, toastMock} = vi.hoisted(() => {
    const toastErrorMock = vi.fn();

    return {toastErrorMock, toastMock: Object.assign(vi.fn(), {error: toastErrorMock})};
});

vi.mock('sonner', () => ({toast: toastMock}));

const submitPasswords = async () => {
    await userEvent.type(screen.getByLabelText('Current Password'), 'current-password');
    await userEvent.type(screen.getByLabelText('New Password'), 'NewPassword1');
    await userEvent.click(screen.getByRole('button', {name: 'Change password'}));
};

describe('AccountProfilePassword', () => {
    beforeEach(() => {
        toastErrorMock.mockClear();
        toastMock.mockClear();
    });

    afterEach(() => {
        vi.unstubAllGlobals();
    });

    it('should say that the password was not changed on every refused attempt', async () => {
        vi.stubGlobal('fetch', vi.fn().mockResolvedValue({status: 400}));

        render(<AccountProfilePassword />);

        await submitPasswords();

        await waitFor(() => expect(toastErrorMock).toHaveBeenCalledTimes(1));

        expect(toastErrorMock.mock.calls[0][0]).toContain('The password was not changed.');
        expect(toastMock).not.toHaveBeenCalled();

        await userEvent.click(screen.getByRole('button', {name: 'Change password'}));

        await waitFor(() => expect(toastErrorMock).toHaveBeenCalledTimes(2));
    });

    it('should confirm a changed password', async () => {
        vi.stubGlobal('fetch', vi.fn().mockResolvedValue({status: 200}));

        render(<AccountProfilePassword />);

        await submitPasswords();

        await waitFor(() => expect(toastMock).toHaveBeenCalledWith('Password has been changed.'));

        expect(toastErrorMock).not.toHaveBeenCalled();
    });
});
