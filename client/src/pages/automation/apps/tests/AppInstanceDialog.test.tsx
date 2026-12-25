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
    loading: false,
}));

vi.mock('@/shared/middleware/graphql', async () => ({
    ...(await vi.importActual<Record<string, unknown>>('@/shared/middleware/graphql')),
    useAppConfirmedNeedsQuery: vi.fn(() => ({
        data: hoisted.loading ? undefined : {appConfirmedNeeds: {appInstanceId: '11', needs: hoisted.confirmedNeeds}},
        isError: hoisted.failing,
    })),
    useUpdateAppInstanceMutation: vi.fn(),
    useUpdateAppInstanceUserAuthMutation: vi.fn(),
}));

const {useAppConfirmedNeedsQuery, useUpdateAppInstanceMutation, useUpdateAppInstanceUserAuthMutation} =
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
        hoisted.loading = false;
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

        const otherVersionSentence =
            'Another version of the app needs sign-in for this table, which is switched off for this app.';

        const signedInSentence = 'This table works only for people who are signed in.';

        const visitorSentence = 'Whoever the app lets in can see and delete these rows.';

        const toTableNeed = (key: string, overrides: Record<string, unknown> = {}) => ({
            columns: {},
            operations: ['READ', 'DELETE'],
            tableName: key,
            ...overrides,
        });

        const toConfirmedTable = (
            key: string,
            need: Record<string, unknown>,
            needHash = key,
            liveNeeds: Record<string, unknown>[] = [need]
        ) => ({
            fillingId: '40',
            key,
            kind: 'TABLE',
            liveNeeds: liveNeeds.map((liveNeed) => toTableNeed(key, liveNeed)),
            movedLinkColumns: [],
            need: toTableNeed(key, need),
            needHash,
            usedByLiveVersion: liveNeeds.length > 0,
        });

        const getTexts = (key: string) =>
            within(screen.getByRole('list', {name: `Who reaches the rows of table "${key}"`}))
                .getAllByRole('listitem')
                .map((item) => item.textContent);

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

            expect(getTexts('stock')).toEqual([visitorSentence]);
            expect(getTexts('requests')).toEqual([signInSentence]);
            expect(getTexts('notes')).toEqual([signInSentence]);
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

            await chooseSignIn('Required');

            expect(screen.queryByText(signInSentence)).not.toBeInTheDocument();
        });

        it.each(['NONE', 'REQUIRED'])('says who reaches the tables with optional sign-in, from %s', async (saved) => {
            hoisted.confirmedNeeds = [
                toConfirmedTable('stock', {}),
                toConfirmedTable('requests', {ownerColumn: 'owner_id'}),
                toConfirmedTable('notes', {
                    operations: ['CREATE'],
                    serverSetValues: {created_by: {type: 'CALLER_ID', value: null}},
                }),
                toConfirmedTable('orders', {}),
                toConfirmedTable('orders', {ownerColumn: 'owner_id'}, 'owned'),
            ];

            renderDialog({userAuthMode: saved});

            expect(screen.queryByText('table "stock"')).not.toBeInTheDocument();

            await chooseSignIn('Optional');

            expect(getTexts('stock')).toEqual([visitorSentence]);
            expect(getTexts('requests')).toEqual([signedInSentence]);
            expect(getTexts('notes')).toEqual([signedInSentence]);
            expect(getTexts('orders')).toEqual([
                visitorSentence,
                'In another version of the app, this table works only for people who are signed in.',
            ]);
            expect(screen.queryByText(signInSentence)).not.toBeInTheDocument();
        });

        it('says in one sentence what two versions open', async () => {
            hoisted.confirmedNeeds = [
                toConfirmedTable('stock', {operations: ['READ']}),
                toConfirmedTable('stock', {operations: ['UPDATE', 'READ']}, 'newer'),
            ];

            renderDialog();

            await chooseSignIn('None');

            expect(getTexts('stock')).toEqual(['Whoever the app lets in can see and change these rows.']);
        });

        it('leaves out what a link opens when the table needs sign-in', async () => {
            hoisted.confirmedNeeds = [
                toConfirmedTable('orders', {
                    columns: {customer: 'LINK'},
                    links: {customer: {columns: {name: 'STRING'}, labelColumn: 'name', tableName: 'customers'}},
                    operations: ['CREATE'],
                    ownerColumn: 'owner_id',
                    writableColumns: ['customer'],
                }),
            ];

            renderDialog();

            await chooseSignIn('None');

            expect(getTexts('orders')).toEqual([signInSentence]);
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
            expect(screen.getAllByText(otherVersionSentence)).toHaveLength(1);
        });

        it('says that whoever the app lets in can search the table a writable link leads to', async () => {
            hoisted.confirmedNeeds = [
                toConfirmedTable('orders', {
                    columns: {customer: 'LINK'},
                    links: {customer: {columns: {name: 'STRING'}, labelColumn: 'name', tableName: 'customers'}},
                    operations: ['CREATE'],
                    writableColumns: ['customer'],
                }),
            ];

            renderDialog();

            await chooseSignIn('None');

            expect(getTexts('orders')).toEqual([
                'Whoever the app lets in can add rows to this table.',
                "Whoever the app lets in can search and see every entry in 'customers' (name), to choose one.",
            ]);
        });

        it('says only that sign-in is needed when the live version added the owner column', async () => {
            hoisted.confirmedNeeds = [toConfirmedTable('requests', {}, 'open', [{ownerColumn: 'owner_id'}])];

            renderDialog();

            await chooseSignIn('None');

            expect(getTexts('requests')).toEqual([signInSentence]);
        });

        it('says what was confirmed for a table no live version uses yet', async () => {
            hoisted.confirmedNeeds = [
                toConfirmedTable('requests', {ownerColumn: 'owner_id'}, 'owned', []),
                toConfirmedTable('stock', {}, 'ahead', []),
            ];

            renderDialog();

            await chooseSignIn('None');

            expect(getTexts('requests')).toEqual([signInSentence]);
            expect(getTexts('stock')).toEqual([visitorSentence]);
        });

        it('says what each of two live versions does with the same confirmed table', async () => {
            hoisted.confirmedNeeds = [
                toConfirmedTable('requests', {}, 'open', [{operations: ['READ']}, {ownerColumn: 'owner_id'}]),
            ];

            renderDialog();

            await chooseSignIn('None');

            expect(getTexts('requests')).toEqual(['Whoever the app lets in can see these rows.', otherVersionSentence]);
        });

        it('has no heading for a table that opens nothing', async () => {
            hoisted.confirmedNeeds = [toConfirmedTable('stock', {operations: []})];

            renderDialog();

            await chooseSignIn('None');

            expect(screen.queryByText('table "stock"')).not.toBeInTheDocument();
        });

        it('asks for the confirmed tables only while the chosen sign-in opens more', async () => {
            renderDialog();

            expect(useAppConfirmedNeedsQuery).toHaveBeenLastCalledWith({appInstanceId: '11'}, {enabled: false});

            await chooseSignIn('Optional');

            expect(useAppConfirmedNeedsQuery).toHaveBeenLastCalledWith({appInstanceId: '11'}, {enabled: true});

            await chooseSignIn('Required');

            expect(useAppConfirmedNeedsQuery).toHaveBeenLastCalledWith({appInstanceId: '11'}, {enabled: false});
        });

        it('waits for the tables before sign-in can be switched off', async () => {
            hoisted.loading = true;

            renderDialog();

            expect(screen.queryByText('Checking the tables of this app...')).not.toBeInTheDocument();
            expect(screen.getByRole('button', {name: 'Save'})).toBeEnabled();

            await chooseSignIn('None');

            expect(screen.getByText('Checking the tables of this app...')).toBeInTheDocument();
            expect(screen.getByRole('button', {name: 'Save'})).toBeDisabled();

            await chooseSignIn('Optional');

            expect(screen.getByRole('button', {name: 'Save'})).toBeDisabled();

            await chooseSignIn('Required');

            expect(screen.getByRole('button', {name: 'Save'})).toBeEnabled();
        });

        it('saves other changes without the tables when sign-in was off already', () => {
            hoisted.loading = true;

            renderDialog({userAuthMode: 'NONE'});

            expect(screen.queryByText('Checking the tables of this app...')).not.toBeInTheDocument();
            expect(screen.getByRole('button', {name: 'Save'})).toBeEnabled();
        });

        it('says that the tables could not be checked when they could not be loaded, and still saves', async () => {
            hoisted.failing = true;
            hoisted.loading = true;

            renderDialog();

            await chooseSignIn('None');

            expect(screen.getByText('The tables of this app could not be checked.')).toBeInTheDocument();
            expect(screen.queryByText('Checking the tables of this app...')).not.toBeInTheDocument();

            await userEvent.click(screen.getByRole('button', {name: 'Save'}));

            await waitFor(() => expect(updateMutation.mutate).toHaveBeenCalled());
        });

        it('keeps the tables it already has when loading them again fails', async () => {
            hoisted.confirmedNeeds = [toConfirmedTable('stock', {})];
            hoisted.failing = true;

            renderDialog();

            await chooseSignIn('None');

            expect(getTexts('stock')).toEqual([visitorSentence]);
            expect(screen.queryByText('The tables of this app could not be checked.')).not.toBeInTheDocument();
        });

        it('says nothing for an app ByteChef runs', () => {
            hoisted.confirmedNeeds = [toConfirmedTable('requests', {ownerColumn: 'owner_id'})];

            renderDialog({hostingTarget: 'BYTECHEF', userAuthMode: 'NONE'});

            expect(screen.queryByText(signInSentence)).not.toBeInTheDocument();
        });
    });
});
