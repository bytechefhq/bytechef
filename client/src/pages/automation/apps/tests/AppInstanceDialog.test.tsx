import {
    mockScrollIntoView,
    render,
    screen,
    stubMutation,
    userEvent,
    waitFor,
    windowResizeObserver,
    within,
} from '@/shared/util/test-utils';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import AppInstanceDialog from '../components/AppInstanceDialog';

const hoisted = vi.hoisted(() => ({
    confirmedNeeds: [] as Record<string, unknown>[],
    failing: false,
}));

vi.mock('@/shared/middleware/graphql', async () => ({
    ...(await vi.importActual<Record<string, unknown>>('@/shared/middleware/graphql')),
    useAppConfirmedNeedsQuery: vi.fn(() => ({
        data: hoisted.failing ? undefined : {appConfirmedNeeds: {appInstanceId: '11', needs: hoisted.confirmedNeeds}},
        isError: hoisted.failing,
    })),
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

        hoisted.confirmedNeeds = [];
        hoisted.failing = false;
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

    describe('with connected tables', () => {
        const signInSentence = 'This table needs sign-in, which is switched off for this app.';

        const visitorSentence = 'Whoever the app lets in can see and delete these rows.';

        const toConfirmedTable = (key: string, need: Record<string, unknown>, needHash = key) => ({
            fillingId: '40',
            key,
            kind: 'TABLE',
            movedLinkColumns: [],
            need: {columns: {}, operations: ['READ', 'DELETE'], tableName: key, ...need},
            needHash,
            usedByLiveVersion: true,
        });

        const renderDialog = (overrides: Record<string, unknown> = {}) =>
            render(
                <AppInstanceDialog
                    appInstance={
                        {
                            hostingTarget: 'SELF_HOSTED',
                            id: '11',
                            url: 'https://crm.example.com',
                            userAuthMode: 'REQUIRED',
                            ...overrides,
                        } as never
                    }
                    onOpenChange={vi.fn()}
                    open={true}
                />
            );

        const chooseSignIn = async (label: string) => {
            await userEvent.click(screen.getByRole('combobox', {name: 'Sign-in'}));
            await userEvent.click(await screen.findByRole('option', {name: label}));
        };

        it('says what is open once sign-in is switched off, and still saves', async () => {
            hoisted.confirmedNeeds = [
                toConfirmedTable('stock', {}),
                toConfirmedTable('requests', {ownerColumn: 'owner_id'}),
                toConfirmedTable('notes', {
                    operations: ['CREATE'],
                    serverSetValues: {created_by: {type: 'CALLER_ID', value: null}},
                }),
                {...toConfirmedTable('chat', {}), kind: 'CONNECTION'},
            ];

            renderDialog();

            expect(screen.queryByText(visitorSentence)).not.toBeInTheDocument();
            expect(screen.queryByText(signInSentence)).not.toBeInTheDocument();

            await chooseSignIn('None');

            const getTexts = (key: string) =>
                within(screen.getByRole('list', {name: `Who reaches the rows of table "${key}"`}))
                    .getAllByRole('listitem')
                    .map((item) => item.textContent);

            expect(getTexts('stock')).toEqual([visitorSentence]);
            expect(getTexts('requests')).toEqual([signInSentence]);
            expect(getTexts('notes')).toEqual(['Whoever the app lets in can add rows to this table.', signInSentence]);
            expect(screen.getByText('table "stock"')).toBeInTheDocument();
            expect(screen.getAllByRole('list')).toHaveLength(3);

            await userEvent.click(screen.getByRole('button', {name: 'Save'}));

            await waitFor(() => expect(updateMutation.mutate).toHaveBeenCalled());
        });

        it('takes the sentences away when sign-in is chosen again', async () => {
            hoisted.confirmedNeeds = [toConfirmedTable('requests', {ownerColumn: 'owner_id'})];

            renderDialog();

            await chooseSignIn('None');

            expect(screen.getByText(signInSentence)).toBeInTheDocument();

            await chooseSignIn('Optional');

            expect(screen.queryByText(signInSentence)).not.toBeInTheDocument();
        });

        it('names a table once when two versions confirmed it', async () => {
            hoisted.confirmedNeeds = [
                toConfirmedTable('stock', {}),
                toConfirmedTable('stock', {}, 'older'),
                toConfirmedTable('stock', {ownerColumn: 'owner_id'}, 'oldest'),
            ];

            renderDialog();

            await chooseSignIn('None');

            expect(screen.getAllByText('table "stock"')).toHaveLength(1);
            expect(screen.getAllByText(visitorSentence)).toHaveLength(1);
            expect(screen.getAllByText(signInSentence)).toHaveLength(1);
        });

        it('says that the tables could not be checked when they could not be loaded', async () => {
            hoisted.failing = true;

            renderDialog();

            await chooseSignIn('None');

            expect(screen.getByText('The tables of this app could not be checked.')).toBeInTheDocument();
        });

        it('says nothing for an app ByteChef runs', () => {
            hoisted.confirmedNeeds = [toConfirmedTable('requests', {ownerColumn: 'owner_id'})];

            renderDialog({hostingTarget: 'BYTECHEF', userAuthMode: 'NONE'});

            expect(screen.queryByText(signInSentence)).not.toBeInTheDocument();
        });
    });
});
