import Button from '@/components/Button/Button';
import {useWorkspaceStore} from '@/pages/automation/stores/useWorkspaceStore';
import {
    act,
    fireEvent,
    mockScrollIntoView,
    render,
    screen,
    stubMutation,
    userEvent,
    waitFor,
    windowResizeObserver,
} from '@/shared/util/test-utils';
import {QueryClient} from '@tanstack/react-query';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import AppDialog from '../components/AppDialog';

const hoisted = vi.hoisted(() => ({
    appCategories: [
        {id: '4', name: 'Sales'},
        {id: '9', name: 'Finance'},
    ],
    appTags: [
        {id: '5', name: 'crm'},
        {id: '6', name: 'internal'},
    ],
    prepareAppIcon: vi.fn<(file: File, signal: AbortSignal) => Promise<File>>(),
    scopes: ['APP_VIEW', 'APP_MANAGE'] as string[],
    updateAppTagsMutateAsync: vi.fn(),
    updateAppTagsPending: false,
}));

vi.mock('@/shared/middleware/graphql', async () => ({
    ...(await vi.importActual<Record<string, unknown>>('@/shared/middleware/graphql')),
    useAppCategoriesQuery: vi.fn(),
    useAppTagsQuery: vi.fn(() => ({data: {appTags: hoisted.appTags}, isLoading: false})),
    useCreateAppMutation: vi.fn(),
    useMyWorkspaceScopesQuery: vi.fn(() => ({data: {myWorkspaceScopes: hoisted.scopes}})),
    useUpdateAppMutation: vi.fn(),
    useUpdateAppTagsMutation: vi.fn(() => ({
        isPending: hoisted.updateAppTagsPending,
        mutateAsync: hoisted.updateAppTagsMutateAsync,
    })),
}));

vi.mock('@/pages/automation/apps/appIcon', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/pages/automation/apps/appIcon')>()),
    prepareAppIcon: hoisted.prepareAppIcon,
}));

const {useAppCategoriesQuery, useCreateAppMutation, useUpdateAppMutation} = await import('@/shared/middleware/graphql');

const loadedCategories = () =>
    ({data: {appCategories: hoisted.appCategories}, isError: false, isLoading: false}) as never;

const lastCategoriesQueryCall = () => vi.mocked(useAppCategoriesQuery).mock.calls.at(-1) as unknown[];

const updateMutation = stubMutation(vi.mocked(useUpdateAppMutation));

const createMutation = stubMutation(vi.mocked(useCreateAppMutation));

const iconFile = (name = 'icon.png') => new File([new Uint8Array(16)], name, {type: 'image/png'});

const chooseIcon = (file = iconFile()) =>
    fireEvent.change(screen.getByLabelText('Icon file'), {target: {files: [file]}});

const holdPreparations = () => {
    const preparations: {reject: (error: Error) => void; resolve: (file: File) => void; signal: AbortSignal}[] = [];

    hoisted.prepareAppIcon.mockImplementation(
        (_file, signal) => new Promise((resolve, reject) => preparations.push({reject, resolve, signal}))
    );

    return preparations;
};

const fetchMock = vi.fn();

const createObjectURLMock = vi.fn();
const revokeObjectURLMock = vi.fn();

const getCategoryInput = () =>
    screen.getAllByRole('combobox').find((combobox) => combobox.tagName === 'INPUT') as HTMLInputElement;

const getTagsInput = () =>
    screen.getAllByRole('combobox').filter((combobox) => combobox.tagName === 'INPUT')[1] as HTMLInputElement;

const existingApp = {description: '', id: '5', name: 'crm', workspaceId: '7'} as never;

describe('AppDialog', () => {
    beforeEach(() => {
        windowResizeObserver();
        mockScrollIntoView();

        if (!Element.prototype.hasPointerCapture) {
            Element.prototype.hasPointerCapture = vi.fn(() => false);
            Element.prototype.setPointerCapture = vi.fn();
            Element.prototype.releasePointerCapture = vi.fn();
        }

        vi.clearAllMocks();

        hoisted.scopes = ['APP_VIEW', 'APP_MANAGE'];
        hoisted.updateAppTagsPending = false;

        vi.mocked(useAppCategoriesQuery).mockImplementation(loadedCategories);

        hoisted.updateAppTagsMutateAsync.mockResolvedValue({updateAppTags: {id: '5', tagIds: []}});

        fetchMock.mockResolvedValue(new Response(null, {status: 204}));

        hoisted.prepareAppIcon.mockImplementation(async (file) => file);

        vi.stubGlobal('fetch', fetchMock);

        let objectUrlCount = 0;

        createObjectURLMock.mockImplementation(() => {
            objectUrlCount += 1;

            return `blob:icon-${objectUrlCount}`;
        });

        URL.createObjectURL = createObjectURLMock;
        URL.revokeObjectURL = revokeObjectURLMock;

        useWorkspaceStore.setState({currentWorkspaceId: 7});
    });

    it('rejects an empty name', async () => {
        render(<AppDialog app={existingApp} onOpenChange={vi.fn()} open={true} />);

        await userEvent.clear(screen.getByLabelText('Name'));
        await userEvent.click(screen.getByRole('button', {name: 'Save'}));

        expect(await screen.findByText('Name is required')).toBeInTheDocument();
        expect(updateMutation.mutate).not.toHaveBeenCalled();
    });

    it('shows the tags of an app being edited', async () => {
        render(
            <AppDialog
                app={{description: '', id: '5', name: 'crm', tagIds: ['5']} as never}
                onOpenChange={vi.fn()}
                open={true}
            />
        );

        expect(await screen.findByText('crm', {selector: 'div'})).toBeInTheDocument();
        expect(screen.queryByText('internal')).not.toBeInTheDocument();
    });

    it('saves changed tags through updateAppTags once the app update succeeds', async () => {
        render(
            <AppDialog
                app={{description: '', id: '5', name: 'crm', tagIds: ['5']} as never}
                onOpenChange={vi.fn()}
                open={true}
            />
        );

        await userEvent.click(getTagsInput());
        await userEvent.click(await screen.findByText('internal'));
        await userEvent.click(screen.getByRole('button', {name: 'Save'}));

        await waitFor(() => {
            expect(updateMutation.mutate).toHaveBeenCalledWith({
                id: '5',
                input: {description: '', name: 'crm', portalDiscoverable: false},
            });
        });

        expect(hoisted.updateAppTagsMutateAsync).not.toHaveBeenCalled();

        updateMutation.triggerOnSuccess({}, {id: '5', input: {}});

        await waitFor(() => {
            expect(hoisted.updateAppTagsMutateAsync).toHaveBeenCalledWith({
                id: '5',
                tags: [
                    {id: '5', name: 'crm'},
                    {id: '6', name: 'internal'},
                ],
            });
        });
    });

    it('does not call updateAppTags when the tags are untouched', async () => {
        render(
            <AppDialog
                app={{description: '', id: '5', name: 'crm', tagIds: ['5']} as never}
                onOpenChange={vi.fn()}
                open={true}
            />
        );

        await userEvent.click(screen.getByRole('button', {name: 'Save'}));

        await waitFor(() => {
            expect(updateMutation.mutate).toHaveBeenCalled();
        });

        updateMutation.triggerOnSuccess({}, {id: '5', input: {}});

        await waitFor(() => {
            expect(screen.queryByRole('button', {name: 'Save'})).toBeInTheDocument();
        });

        expect(hoisted.updateAppTagsMutateAsync).not.toHaveBeenCalled();
    });

    it('updates an existing app, clearing the description with an empty string', async () => {
        render(
            <AppDialog app={{description: 'old', id: '5', name: 'crm'} as never} onOpenChange={vi.fn()} open={true} />
        );

        expect(screen.queryByText('Hosting target')).not.toBeInTheDocument();

        await userEvent.clear(screen.getByLabelText('Description'));
        await userEvent.click(screen.getByRole('button', {name: 'Save'}));

        await waitFor(() => {
            expect(updateMutation.mutate).toHaveBeenCalledWith({
                id: '5',
                input: {description: '', name: 'crm', portalDiscoverable: false},
            });
        });
    });

    it('shows the current app values when the edit dialog is reopened after a save', async () => {
        const app = {description: '', id: '5', name: 'crm'} as never;

        const {rerender} = render(<AppDialog app={app} triggerNode={<Button label="Edit" />} />);

        await userEvent.click(screen.getByRole('button', {name: 'Edit'}));
        await userEvent.clear(screen.getByLabelText('Name'));
        await userEvent.type(screen.getByLabelText('Name'), 'crm-renamed');
        await userEvent.click(screen.getByRole('button', {name: 'Save'}));

        updateMutation.triggerOnSuccess(undefined, undefined);

        rerender(
            <AppDialog
                app={{description: '', id: '5', name: 'crm-renamed'} as never}
                triggerNode={<Button label="Edit" />}
            />
        );

        await userEvent.click(await screen.findByRole('button', {name: 'Edit'}));

        expect(await screen.findByLabelText('Name')).toHaveValue('crm-renamed');
    });

    it('says which pictures an icon can be made of', () => {
        render(<AppDialog app={existingApp} onOpenChange={vi.fn()} open={true} />);

        expect(screen.getByText('PNG, JPEG or WebP. Larger pictures are made smaller.')).toBeInTheDocument();
    });

    it('previews and uploads the redrawn icon and never the chosen file', async () => {
        const redrawnFile = iconFile('photo.jpg');

        hoisted.prepareAppIcon.mockResolvedValue(redrawnFile);

        render(<AppDialog app={existingApp} onOpenChange={vi.fn()} open={true} />);

        chooseIcon(iconFile('photo.webp'));

        expect(await screen.findByText('Selected: photo.jpg')).toBeInTheDocument();
        expect(createObjectURLMock).toHaveBeenCalledExactlyOnceWith(redrawnFile);

        await userEvent.click(screen.getByRole('button', {name: 'Save'}));

        updateMutation.triggerOnSuccess(undefined, undefined);

        await waitFor(() => expect(fetchMock).toHaveBeenCalledOnce());

        expect(fetchMock.mock.calls[0][1].body.get('file')).toBe(redrawnFile);
    });

    it('says that the icon is prepared and cannot be saved until it is ready', async () => {
        const preparations = holdPreparations();

        render(<AppDialog app={existingApp} onOpenChange={vi.fn()} open={true} />);

        chooseIcon();

        expect(screen.getByRole('status')).toHaveTextContent('Preparing the icon...');
        expect(screen.getByRole('button', {name: 'Save'})).toBeDisabled();

        await act(async () => preparations[0].resolve(iconFile()));

        expect(screen.queryByText('Preparing the icon...')).not.toBeInTheDocument();
        expect(screen.getByText('Selected: icon.png')).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Save'})).toBeEnabled();
    });

    it('announces in one lasting element that the icon is prepared and which one is selected', async () => {
        const preparations = holdPreparations();

        render(<AppDialog app={existingApp} onOpenChange={vi.fn()} open={true} />);

        const status = screen.getByRole('status');

        expect(status).toBeEmptyDOMElement();

        chooseIcon();

        expect(status).toHaveTextContent(/^Preparing the icon...$/);

        await act(async () => preparations[0].resolve(iconFile('photo.jpg')));

        expect(status).toHaveTextContent(/^Selected: photo.jpg$/);

        chooseIcon();

        expect(status).toHaveTextContent(/^Preparing the icon...$/);

        await userEvent.click(screen.getByRole('button', {name: 'Remove icon'}));

        expect(status).toBeEmptyDOMElement();
        expect(screen.getByRole('status')).toBe(status);
    });

    it('leaves the icon as it was after an error', async () => {
        const preparations = holdPreparations();

        render(<AppDialog app={existingApp} onOpenChange={vi.fn()} open={true} />);

        chooseIcon();

        await act(async () => preparations[0].resolve(iconFile('first.png')));

        chooseIcon();

        await act(async () => preparations[1].reject(new Error('The icon must be a PNG, JPEG or WebP image.')));

        expect(screen.getByRole('alert')).toHaveTextContent('The icon must be a PNG, JPEG or WebP image.');
        expect(screen.getByText('Selected: first.png')).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Save'})).toBeEnabled();
        expect(fetchMock).not.toHaveBeenCalled();
    });

    it('keeps a removed icon removed when the next one cannot be used', async () => {
        hoisted.prepareAppIcon.mockRejectedValue(new Error('Refused'));

        render(
            <AppDialog
                app={{description: '', hasIcon: true, id: '5', name: 'crm'} as never}
                onOpenChange={vi.fn()}
                open={true}
            />
        );

        await userEvent.click(screen.getByRole('button', {name: 'Remove icon'}));

        chooseIcon();

        expect(await screen.findByRole('alert')).toHaveTextContent('Refused');
        expect(screen.queryByRole('img', {name: 'Current icon'})).not.toBeInTheDocument();
    });

    it('takes the second choice when the first one is still being prepared', async () => {
        const preparations = holdPreparations();

        render(<AppDialog app={existingApp} onOpenChange={vi.fn()} open={true} />);

        chooseIcon();
        chooseIcon();

        expect(preparations[0].signal.aborted).toBe(true);
        expect(preparations[1].signal.aborted).toBe(false);

        await act(async () => preparations[0].resolve(iconFile('first.png')));

        expect(screen.queryByText(/Selected:/)).not.toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Save'})).toBeDisabled();

        await act(async () => preparations[1].resolve(iconFile('second.png')));

        expect(screen.getByText('Selected: second.png')).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Save'})).toBeEnabled();
    });

    it('ends the preparation when the icon is removed', async () => {
        const preparations = holdPreparations();

        render(<AppDialog app={existingApp} onOpenChange={vi.fn()} open={true} />);

        chooseIcon();

        await userEvent.click(screen.getByRole('button', {name: 'Remove icon'}));

        expect(preparations[0].signal.aborted).toBe(true);
        expect(screen.getByRole('button', {name: 'Save'})).toBeEnabled();

        await act(async () => preparations[0].reject(new Error('Too late')));

        expect(screen.queryByRole('alert')).not.toBeInTheDocument();
        expect(screen.queryByText(/Selected:/)).not.toBeInTheDocument();
    });

    it('ends the preparation when the dialog is closed and starts anew when it is opened again', async () => {
        const preparations = holdPreparations();

        render(<AppDialog app={existingApp} triggerNode={<Button label="Edit" />} />);

        await userEvent.click(screen.getByRole('button', {name: 'Edit'}));

        chooseIcon();

        await userEvent.click(screen.getByRole('button', {name: 'Cancel'}));

        expect(preparations[0].signal.aborted).toBe(true);

        await act(async () => preparations[0].resolve(iconFile()));

        await userEvent.click(screen.getByRole('button', {name: 'Edit'}));

        expect(screen.queryByText(/Selected:/)).not.toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Save'})).toBeEnabled();
    });

    it('does not take another icon while the app is saved', () => {
        hoisted.updateAppTagsPending = true;

        render(<AppDialog app={existingApp} onOpenChange={vi.fn()} open={true} />);

        expect(screen.getByRole('button', {name: 'Upload icon'})).toBeDisabled();
    });

    it('previews the current icon from the admin endpoint and removes it after the save', async () => {
        render(
            <AppDialog
                app={{description: '', hasIcon: true, id: '5', name: 'crm'} as never}
                onOpenChange={vi.fn()}
                open={true}
            />
        );

        expect(screen.getByRole('img', {name: 'Current icon'}).getAttribute('src')).toMatch(
            /^\/api\/automation\/internal\/apps\/5\/icon(\?v=\d+)?$/
        );

        await userEvent.click(screen.getByRole('button', {name: 'Remove icon'}));
        await userEvent.click(screen.getByRole('button', {name: 'Save'}));

        await waitFor(() => {
            expect(updateMutation.mutate).toHaveBeenCalled();
        });

        expect(fetchMock).not.toHaveBeenCalled();

        updateMutation.triggerOnSuccess(undefined, undefined);

        await waitFor(() => {
            expect(fetchMock).toHaveBeenCalledWith(
                '/api/automation/internal/apps/5/icon',
                expect.objectContaining({method: 'DELETE'})
            );
        });
    });

    it('keeps the edit dialog open with the server error when replacing the icon fails', async () => {
        const onOpenChange = vi.fn();

        fetchMock.mockResolvedValue(new Response(JSON.stringify({title: 'Icon too large'}), {status: 400}));

        render(
            <AppDialog
                app={{description: '', hasIcon: false, id: '5', name: 'crm'} as never}
                onOpenChange={onOpenChange}
                open={true}
            />
        );

        chooseIcon();

        await screen.findByText('Selected: icon.png');

        await userEvent.click(screen.getByRole('button', {name: 'Save'}));

        await waitFor(() => {
            expect(updateMutation.mutate).toHaveBeenCalled();
        });

        updateMutation.triggerOnSuccess(undefined, undefined);

        expect(await screen.findByRole('alert')).toHaveTextContent(
            'The app was saved, but its icon was not changed: Icon too large'
        );
        expect(onOpenChange).not.toHaveBeenCalledWith(false);
    });

    it('takes another icon after an upload that failed', async () => {
        const onOpenChange = vi.fn();

        fetchMock.mockResolvedValueOnce(new Response(JSON.stringify({title: 'Not stored'}), {status: 500}));

        render(<AppDialog app={existingApp} onOpenChange={onOpenChange} open={true} />);

        const saveIcon = async (name: string) => {
            chooseIcon(iconFile(name));

            await screen.findByText(`Selected: ${name}`);

            await userEvent.click(screen.getByRole('button', {name: 'Save'}));

            updateMutation.triggerOnSuccess(undefined, undefined);
        };

        await saveIcon('first.png');

        await screen.findByRole('alert');

        expect(screen.getByRole('button', {name: 'Replace icon'})).toBeEnabled();
        expect(screen.getByRole('button', {name: 'Remove icon'})).toBeEnabled();

        await saveIcon('second.png');

        await waitFor(() => expect(onOpenChange).toHaveBeenCalledWith(false));

        expect(fetchMock.mock.calls[1][1].body.get('file').name).toBe('second.png');
    });

    it('labels the App Portal switch above it like the other fields', async () => {
        render(<AppDialog app={existingApp} onOpenChange={vi.fn()} open={true} />);

        const portalLabel = await screen.findByText('Show in App Portal', {selector: 'label'});
        const portalSwitch = screen.getByRole('switch', {name: 'Show in App Portal'});

        expect(portalLabel.compareDocumentPosition(portalSwitch) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
    });

    it('sends a new category by name when one is typed', async () => {
        render(<AppDialog app={existingApp} onOpenChange={vi.fn()} open={true} />);

        await userEvent.type(getCategoryInput(), 'Operations');
        await userEvent.click(await screen.findByText('Create "Operations"'));
        await userEvent.click(screen.getByRole('button', {name: 'Save'}));

        await waitFor(() => {
            expect(updateMutation.mutate).toHaveBeenCalledWith(
                expect.objectContaining({
                    input: expect.objectContaining({category: {name: 'Operations'}, portalDiscoverable: false}),
                })
            );
        });
    });

    it('hints when an app appears in the portal', () => {
        render(<AppDialog app={existingApp} onOpenChange={vi.fn()} open={true} />);

        expect(screen.getByText(/only when it is active and has an instance you can open/)).toBeInTheDocument();
        expect(screen.getByText(/only where it is deployed outside Development/)).toBeInTheDocument();
    });

    it('leaves an untouched category as it was and sends the portal switch on update', async () => {
        render(
            <AppDialog
                app={{categoryId: '9', description: '', id: '5', name: 'crm', portalDiscoverable: false} as never}
                onOpenChange={vi.fn()}
                open={true}
            />
        );

        expect(await screen.findByText('Finance')).toBeInTheDocument();

        await userEvent.click(screen.getByRole('switch', {name: 'Show in App Portal'}));
        await userEvent.click(screen.getByRole('button', {name: 'Save'}));

        await waitFor(() => {
            expect(updateMutation.mutate).toHaveBeenCalledWith({
                id: '5',
                input: {description: '', name: 'crm', portalDiscoverable: true},
            });
        });
    });

    it('sends a changed category on update', async () => {
        render(
            <AppDialog
                app={{categoryId: '9', description: '', id: '5', name: 'crm', portalDiscoverable: true} as never}
                onOpenChange={vi.fn()}
                open={true}
            />
        );

        await userEvent.click(getCategoryInput());
        await userEvent.click(await screen.findByText('Sales'));
        await userEvent.click(screen.getByRole('button', {name: 'Save'}));

        await waitFor(() => {
            expect(updateMutation.mutate).toHaveBeenCalledWith({
                id: '5',
                input: {category: {id: '4'}, description: '', name: 'crm', portalDiscoverable: true},
            });
        });
    });

    it('previews a pending icon from an object URL and revokes it when the file changes and on unmount', async () => {
        const {unmount} = render(<AppDialog app={existingApp} onOpenChange={vi.fn()} open={true} />);

        chooseIcon(iconFile('first.png'));

        expect(await screen.findByRole('img', {name: 'Selected icon'})).toHaveAttribute('src', 'blob:icon-1');

        chooseIcon(iconFile('second.png'));

        await waitFor(() => {
            expect(screen.getByRole('img', {name: 'Selected icon'})).toHaveAttribute('src', 'blob:icon-2');
        });

        expect(revokeObjectURLMock).toHaveBeenCalledWith('blob:icon-1');

        unmount();

        expect(revokeObjectURLMock).toHaveBeenCalledWith('blob:icon-2');
    });

    it('does not show the cached old icon after a successful replace', async () => {
        const app = {description: '', hasIcon: true, id: '77', name: 'crm'} as never;

        const {unmount} = render(<AppDialog app={app} onOpenChange={vi.fn()} open={true} />);

        const srcBefore = screen.getByRole('img', {name: 'Current icon'}).getAttribute('src');

        chooseIcon();

        await screen.findByText('Selected: icon.png');

        await userEvent.click(screen.getByRole('button', {name: 'Save'}));

        updateMutation.triggerOnSuccess(undefined, undefined);

        await waitFor(() => {
            expect(fetchMock).toHaveBeenCalledTimes(1);
        });

        unmount();

        render(<AppDialog app={app} onOpenChange={vi.fn()} open={true} />);

        const srcAfter = screen.getByRole('img', {name: 'Current icon'}).getAttribute('src');

        expect(srcAfter).not.toBe(srcBefore);
        expect(srcAfter).toMatch(/^\/api\/automation\/internal\/apps\/77\/icon\?v=/);
    });

    it('loads the categories for an open dialog of someone who may manage apps', () => {
        render(<AppDialog app={existingApp} onOpenChange={vi.fn()} open={true} />);

        expect(lastCategoriesQueryCall()).toEqual([{workspaceId: '7'}, expect.objectContaining({enabled: true})]);
    });

    it('does not load the categories while the dialog is closed', () => {
        render(<AppDialog app={existingApp} triggerNode={<Button label="Edit" />} />);

        expect(lastCategoriesQueryCall()[1]).toEqual(expect.objectContaining({enabled: false}));
    });

    it('does not load the categories without a workspace id', () => {
        useWorkspaceStore.setState({currentWorkspaceId: undefined});

        render(<AppDialog app={{description: '', id: '5', name: 'crm'} as never} onOpenChange={vi.fn()} open={true} />);

        const [variables, options] = lastCategoriesQueryCall();

        expect(options).toEqual(expect.objectContaining({enabled: false}));
        expect(variables).not.toEqual({workspaceId: 'undefined'});
    });

    it('does not load the categories for someone who may not manage apps', () => {
        hoisted.scopes = ['APP_VIEW'];

        render(<AppDialog app={existingApp} onOpenChange={vi.fn()} open={true} />);

        expect(lastCategoriesQueryCall()[1]).toEqual(expect.objectContaining({enabled: false}));
    });

    it('saves the other fields and leaves the category untouched when the categories cannot be loaded', async () => {
        vi.mocked(useAppCategoriesQuery).mockImplementation(
            () => ({data: undefined, error: new Error('failed'), isError: true, isLoading: false}) as never
        );

        render(
            <AppDialog
                app={{categoryId: '9', description: '', id: '5', name: 'crm', portalDiscoverable: false} as never}
                onOpenChange={vi.fn()}
                open={true}
            />
        );

        await userEvent.clear(screen.getByLabelText('Name'));
        await userEvent.type(screen.getByLabelText('Name'), 'crm-renamed');
        await userEvent.click(screen.getByRole('button', {name: 'Save'}));

        await waitFor(() => {
            expect(updateMutation.mutate).toHaveBeenCalledWith({
                id: '5',
                input: {description: '', name: 'crm-renamed', portalDiscoverable: false},
            });
        });
    });

    it('refreshes the categories after a save that created one by name', async () => {
        const invalidateQueriesSpy = vi.spyOn(QueryClient.prototype, 'invalidateQueries');

        render(<AppDialog app={existingApp} onOpenChange={vi.fn()} open={true} />);

        await userEvent.type(getCategoryInput(), 'Operations');
        await userEvent.click(await screen.findByText('Create "Operations"'));
        await userEvent.click(screen.getByRole('button', {name: 'Save'}));

        await waitFor(() => {
            expect(updateMutation.mutate).toHaveBeenCalled();
        });

        const updateVariables = updateMutation.mutate.mock.calls[0][0];

        invalidateQueriesSpy.mockClear();

        updateMutation.triggerOnSuccess({}, updateVariables);

        expect(invalidateQueriesSpy).toHaveBeenCalledWith({queryKey: ['appCategories']});

        invalidateQueriesSpy.mockRestore();
    });

    it('says that the current icon could not be loaded until another one is chosen', async () => {
        const preparations = holdPreparations();

        render(
            <AppDialog
                app={{description: '', hasIcon: true, id: '5', name: 'crm'} as never}
                onOpenChange={vi.fn()}
                open={true}
            />
        );

        expect(screen.queryByRole('alert')).not.toBeInTheDocument();

        fireEvent.error(screen.getByRole('img', {name: 'Current icon'}));

        expect(screen.getByRole('alert')).toHaveTextContent(
            /^The current icon could not be loaded. Open this dialog again, or upload the icon again.$/
        );
        expect(screen.getByRole('button', {name: 'Save'})).toBeEnabled();

        chooseIcon();

        expect(screen.queryByRole('alert')).not.toBeInTheDocument();

        await act(async () => preparations[0].resolve(iconFile()));

        expect(screen.queryByRole('alert')).not.toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: 'Remove icon'}));

        expect(screen.queryByRole('alert')).not.toBeInTheDocument();
    });

    it.each([
        ['more pixels than the app shows', 'BYTECHEF', {height: 4000, width: 4001}, true],
        ['as many pixels as the app shows', 'BYTECHEF', {height: 4000, width: 4000}, false],
        ['more pixels than the app shows, on its own host', 'STANDALONE', {height: 4000, width: 4001}, false],
    ])('checks the current icon with %s', (_case, kind, {height, width}, isTooLarge) => {
        render(
            <AppDialog
                app={{description: '', hasIcon: true, id: '5', kind, name: 'crm'} as never}
                onOpenChange={vi.fn()}
                open={true}
            />
        );

        const image = screen.getByRole('img', {name: 'Current icon'});

        Object.defineProperties(image, {naturalHeight: {value: height}, naturalWidth: {value: width}});

        fireEvent.load(image);

        expect(image).toBeInTheDocument();
        expect(screen.queryAllByRole('alert').map(({textContent}) => textContent)).toEqual(
            isTooLarge ? ['This icon is too large to be shown in the app. Upload it again.'] : []
        );
    });

    it('takes no other choice and no second save while the icon is uploaded', async () => {
        let answer: (response: Response) => void = () => {};

        fetchMock.mockImplementationOnce(
            () =>
                new Promise<Response>((resolve) => {
                    answer = resolve;
                })
        );

        const onOpenChange = vi.fn();

        render(<AppDialog app={existingApp} onOpenChange={onOpenChange} open={true} />);

        chooseIcon();

        await screen.findByText('Selected: icon.png');

        await userEvent.click(screen.getByRole('button', {name: 'Save'}));

        updateMutation.triggerOnSuccess(undefined, undefined);

        expect(await screen.findByText('Saving the icon...')).toBeInTheDocument();
        expect(fetchMock).toHaveBeenCalledOnce();

        for (const name of ['Replace icon', 'Remove icon', 'Save']) {
            expect(screen.getByRole('button', {name})).toBeDisabled();
        }

        await act(async () => answer(new Response(null, {status: 204})));

        await waitFor(() => expect(onOpenChange).toHaveBeenCalledWith(false));
    });

    it('shows the icon again after a replace that follows a failed preview', async () => {
        render(
            <AppDialog
                app={{description: '', hasIcon: true, id: '88', name: 'crm'} as never}
                onOpenChange={vi.fn()}
                open={true}
            />
        );

        fireEvent.error(screen.getByRole('img', {name: 'Current icon'}));

        expect(screen.queryByRole('img', {name: 'Current icon'})).not.toBeInTheDocument();

        chooseIcon();

        await screen.findByText('Selected: icon.png');

        await userEvent.click(screen.getByRole('button', {name: 'Save'}));

        updateMutation.triggerOnSuccess(undefined, undefined);

        expect(await screen.findByRole('img', {name: 'Current icon'})).toHaveAttribute(
            'src',
            expect.stringMatching(/^\/api\/automation\/internal\/apps\/88\/icon\?v=/)
        );
    });

    it('never renders a revoked object URL when the pending file is replaced or cleared', async () => {
        const srcsRenderedAtRevoke: Array<string | null> = [];

        revokeObjectURLMock.mockImplementation(() => {
            document.querySelectorAll('img').forEach((image) => srcsRenderedAtRevoke.push(image.getAttribute('src')));
        });

        render(<AppDialog app={existingApp} onOpenChange={vi.fn()} open={true} />);

        chooseIcon(iconFile('first.png'));

        expect(await screen.findByRole('img', {name: 'Selected icon'})).toHaveAttribute('src', 'blob:icon-1');

        chooseIcon(iconFile('second.png'));

        await waitFor(() => {
            expect(screen.getByRole('img', {name: 'Selected icon'})).toHaveAttribute('src', 'blob:icon-2');
        });

        expect(revokeObjectURLMock).toHaveBeenCalledWith('blob:icon-1');
        expect(srcsRenderedAtRevoke).not.toContain('blob:icon-1');

        await userEvent.click(screen.getByRole('button', {name: 'Remove icon'}));

        await waitFor(() => {
            expect(revokeObjectURLMock).toHaveBeenCalledWith('blob:icon-2');
        });

        expect(srcsRenderedAtRevoke).not.toContain('blob:icon-2');
        expect(screen.queryByRole('img', {name: 'Selected icon'})).not.toBeInTheDocument();
    });

    it('creates an app in the project with where it runs', async () => {
        const onCreated = vi.fn();

        render(<AppDialog onCreated={onCreated} onOpenChange={vi.fn()} open={true} projectId="3" />);

        expect(screen.getByText('New App')).toBeInTheDocument();
        expect(screen.queryByText('Icon')).not.toBeInTheDocument();

        expect(
            screen.getByText(
                'You host the app yourself. It calls ByteChef with a key and can use workflows, data tables, connections and API collections.'
            )
        ).toBeInTheDocument();

        await userEvent.type(screen.getByLabelText('Name'), 'Invoice approvals');
        await userEvent.click(screen.getByRole('radio', {name: /Runs on its own host/}));
        await userEvent.click(screen.getByRole('button', {name: 'Create'}));

        await waitFor(() => {
            expect(createMutation.mutate).toHaveBeenCalledWith({
                input: {description: '', kind: 'STANDALONE', name: 'Invoice approvals', portalDiscoverable: false},
                projectId: '3',
            });
        });

        createMutation.triggerOnSuccess(
            {createApp: {id: '5', kind: 'STANDALONE', name: 'Invoice approvals', projectId: '3'}},
            {input: {}, projectId: '3'}
        );

        await waitFor(() => {
            expect(onCreated).toHaveBeenCalledWith({
                id: '5',
                kind: 'STANDALONE',
                name: 'Invoice approvals',
                projectId: '3',
            });
        });
    });

    it('creates an app ByteChef runs unless told otherwise', async () => {
        render(<AppDialog onOpenChange={vi.fn()} open={true} projectId="3" />);

        await userEvent.type(screen.getByLabelText('Name'), 'Requests');
        await userEvent.click(screen.getByRole('button', {name: 'Create'}));

        await waitFor(() => {
            expect(createMutation.mutate).toHaveBeenCalledWith({
                input: {description: '', kind: 'BYTECHEF', name: 'Requests', portalDiscoverable: false},
                projectId: '3',
            });
        });
    });
});
