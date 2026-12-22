import {
    mockScrollIntoView,
    render,
    screen,
    stubMutation,
    userEvent,
    waitFor,
    windowResizeObserver,
} from '@/shared/util/test-utils';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import AppInstanceDialog from '../components/AppInstanceDialog';

vi.mock('@/shared/middleware/graphql', async () => ({
    ...(await vi.importActual<Record<string, unknown>>('@/shared/middleware/graphql')),
    useUpdateAppInstanceMutation: vi.fn(),
    useUpdateAppInstanceUserAuthMutation: vi.fn(),
}));

const {useUpdateAppInstanceMutation, useUpdateAppInstanceUserAuthMutation} =
    await import('@/shared/middleware/graphql');

const updateMutation = stubMutation(vi.mocked(useUpdateAppInstanceMutation));
const updateUserAuthMutation = stubMutation(vi.mocked(useUpdateAppInstanceUserAuthMutation));

const existingInstance = {
    hostingTarget: 'VERCEL',
    id: '11',
    url: 'https://crm.example.com',
    userAuthMode: 'NONE',
} as never;

const instanceWithoutUrl = {
    hostingTarget: 'VERCEL',
    id: '11',
    url: '',
    userAuthMode: 'NONE',
} as never;

describe('AppInstanceDialog', () => {
    beforeEach(() => {
        windowResizeObserver();
        mockScrollIntoView();

        if (!Element.prototype.hasPointerCapture) {
            Element.prototype.hasPointerCapture = vi.fn(() => false);
            Element.prototype.setPointerCapture = vi.fn();
            Element.prototype.releasePointerCapture = vi.fn();
        }

        vi.clearAllMocks();
    });

    it('updates an existing instance, including its URL', async () => {
        render(<AppInstanceDialog appInstance={instanceWithoutUrl} onOpenChange={vi.fn()} open={true} />);

        expect(screen.queryByLabelText('Name')).not.toBeInTheDocument();

        await userEvent.type(screen.getByLabelText('URL'), 'https://crm.example.com');
        await userEvent.click(screen.getByRole('button', {name: 'Save'}));

        await waitFor(() => {
            expect(updateMutation.mutate).toHaveBeenCalledWith({
                id: '11',
                input: {hostingTarget: 'VERCEL', url: 'https://crm.example.com'},
            });
        });
    });

    it.each(['ftp://crm.example.com', 'javascript:alert(1)', 'mailto:ops@example.com'])(
        'refuses %s as the URL of an instance',
        async (url) => {
            render(<AppInstanceDialog appInstance={instanceWithoutUrl} onOpenChange={vi.fn()} open={true} />);

            await userEvent.type(screen.getByLabelText('URL'), url);
            await userEvent.click(screen.getByRole('button', {name: 'Save'}));

            expect(await screen.findByText('URL must be an http or https URL')).toBeInTheDocument();
            expect(updateMutation.mutate).not.toHaveBeenCalled();
        }
    );

    it('shows the current sign-in mode of an existing instance', () => {
        render(<AppInstanceDialog appInstance={existingInstance} onOpenChange={vi.fn()} open={true} />);

        expect(screen.getByRole('combobox', {name: 'Sign-in'})).toHaveTextContent('None');
    });

    it('changes the sign-in mode of an existing instance through the dedicated mutation', async () => {
        render(<AppInstanceDialog appInstance={existingInstance} onOpenChange={vi.fn()} open={true} />);

        await userEvent.click(screen.getByRole('combobox', {name: 'Sign-in'}));
        await userEvent.click(await screen.findByRole('option', {name: 'Optional'}));
        await userEvent.click(screen.getByRole('button', {name: 'Save'}));

        await waitFor(() => {
            expect(updateMutation.mutate).toHaveBeenCalledWith({
                id: '11',
                input: {hostingTarget: 'VERCEL', url: 'https://crm.example.com'},
            });
        });

        expect(updateUserAuthMutation.mutate).not.toHaveBeenCalled();

        updateMutation.triggerOnSuccess(undefined, undefined);

        expect(updateUserAuthMutation.mutate).toHaveBeenCalledWith({id: '11', userAuthMode: 'OPTIONAL'});
    });

    it('leaves the sign-in mode alone when it is not changed', async () => {
        render(<AppInstanceDialog appInstance={existingInstance} onOpenChange={vi.fn()} open={true} />);

        await userEvent.click(screen.getByRole('button', {name: 'Save'}));

        await waitFor(() => {
            expect(updateMutation.mutate).toHaveBeenCalled();
        });

        updateMutation.triggerOnSuccess(undefined, undefined);

        expect(updateUserAuthMutation.mutate).not.toHaveBeenCalled();
    });

    it('edits an instance run by ByteChef without URL, sign-in or another hosting target', async () => {
        render(
            <AppInstanceDialog
                appInstance={
                    {
                        hostingTarget: 'BYTECHEF',
                        id: '11',
                        url: null,
                        userAuthMode: 'REQUIRED',
                    } as never
                }
                onOpenChange={vi.fn()}
                open={true}
            />
        );

        expect(screen.queryByLabelText('URL')).not.toBeInTheDocument();
        expect(screen.queryByRole('combobox', {name: 'Sign-in'})).not.toBeInTheDocument();
        expect(screen.getByRole('combobox', {name: 'Hosting target'})).toBeDisabled();

        await userEvent.click(screen.getByRole('button', {name: 'Save'}));

        await waitFor(() => {
            expect(updateMutation.mutate).toHaveBeenCalledWith({
                id: '11',
                input: {hostingTarget: 'BYTECHEF', url: ''},
            });
        });
    });

    it('does not offer ByteChef as the new hosting target of an existing instance', async () => {
        render(<AppInstanceDialog appInstance={existingInstance} onOpenChange={vi.fn()} open={true} />);

        await userEvent.click(screen.getByRole('combobox', {name: 'Hosting target'}));

        expect(await screen.findByRole('option', {name: 'Vercel'})).toBeInTheDocument();
        expect(screen.queryByRole('option', {name: 'ByteChef'})).not.toBeInTheDocument();
    });
});
