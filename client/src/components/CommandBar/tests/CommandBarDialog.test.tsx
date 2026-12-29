import CommandBarDialog from '@/components/CommandBar/CommandBarDialog';
import {usePlatformTypeStore} from '@/pages/home/stores/usePlatformTypeStore';
import {type CommandSourceI, type CommandType, type ParentCommandI} from '@/shared/command-bar/types';
import {useCommandBarStore} from '@/shared/command-bar/useCommandBarStore';
import {useCommandRecentsStore} from '@/shared/command-bar/useCommandRecentsStore';
import {registerCommandSource, useCommandSourceRegistry} from '@/shared/command-bar/useCommandSourceRegistry';
import {authenticationStore} from '@/shared/stores/useAuthenticationStore';
import {render, screen, waitFor} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {DatabaseIcon, type LucideIcon, ZapIcon} from 'lucide-react';
import {MemoryRouter} from 'react-router-dom';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

const {navigateMock} = vi.hoisted(() => ({navigateMock: vi.fn()}));

vi.mock('react-router-dom', async () => ({
    ...(await vi.importActual<typeof import('react-router-dom')>('react-router-dom')),
    useNavigate: () => navigateMock,
}));

const WORKFLOW_RESULT_ROUTE = '/automation/projects/1/project-workflows/2';

const renderDialog = (pathname = '/') =>
    render(
        <MemoryRouter initialEntries={[pathname]}>
            <CommandBarDialog />
        </MemoryRouter>
    );

const registerCommands = (commands: CommandType[]) => registerCommandSource({getCommands: () => commands, id: 'test'});

const openWorkflowCommand = (
    resolve: ParentCommandI['children']['resolve'] = async () => [],
    overrides: Partial<ParentCommandI> = {}
): ParentCommandI => ({
    children: {minQueryLength: 0, placeholder: 'Search by workflow name...', resolve},
    id: 'resource.open.WORKFLOW',
    title: 'Open workflow',
    ...overrides,
});

const openWorkflowWithIcon = (icon?: LucideIcon): ParentCommandI => openWorkflowCommand(undefined, {icon});

const addWorkflowRecent = (userId = '1') =>
    useCommandRecentsStore.getState().addRecent(userId, {
        actions: [{to: WORKFLOW_RESULT_ROUTE, type: 'navigate'}],
        id: 'resource.WORKFLOW.2',
        title: 'My workflow',
    });

const expectBefore = (first: Element, second: Element) =>
    expect(first.compareDocumentPosition(second) & Node.DOCUMENT_POSITION_FOLLOWING).toBe(
        Node.DOCUMENT_POSITION_FOLLOWING
    );

describe('CommandBarDialog', () => {
    beforeEach(() => {
        navigateMock.mockClear();
        useCommandSourceRegistry.getState().reset();
        useCommandRecentsStore.getState().reset();
        usePlatformTypeStore.setState({currentType: undefined});
        useCommandBarStore.getState().setOpen(false);
        useCommandBarStore.getState().setOpen(true);
        authenticationStore.setState({account: {id: 1} as never, authenticated: true});
    });

    afterEach(() => {
        vi.restoreAllMocks();
    });

    it('renders registered commands under their group heading', () => {
        registerCommands([
            {
                actions: [{to: '/automation/projects', type: 'navigate'}],
                group: 'Navigation',
                id: 'nav.projects',
                title: 'Go to Projects',
            },
        ]);

        renderDialog();

        expect(screen.getByText('Navigation')).toBeInTheDocument();
        expect(screen.getByText('Go to Projects')).toBeInTheDocument();
    });

    it('focuses the input when it opens', () => {
        renderDialog();

        expect(screen.getByPlaceholderText('Type a command or search...')).toHaveFocus();
    });

    it('runs the actions of a selected command', async () => {
        registerCommands([
            {actions: [{to: '/automation/projects', type: 'navigate'}], id: 'nav.projects', title: 'Go to Projects'},
        ]);

        renderDialog();

        await userEvent.click(screen.getByText('Go to Projects'));

        expect(navigateMock).toHaveBeenCalledWith('/automation/projects');
    });

    it('runs the command chosen with the arrow keys and Enter', async () => {
        registerCommands([
            {actions: [{to: '/first', type: 'navigate'}], id: 'first', title: 'First command'},
            {actions: [{to: '/second', type: 'navigate'}], id: 'second', title: 'Second command'},
        ]);

        renderDialog();

        await userEvent.keyboard('{ArrowDown}{Enter}');

        expect(navigateMock).toHaveBeenCalledWith('/second');
    });

    it('selects the right command when two commands share a title', async () => {
        registerCommands([
            {actions: [{to: '/first', type: 'navigate'}], id: 'first', subtitle: 'Sales', title: 'Customers'},
            {actions: [{to: '/second', type: 'navigate'}], id: 'second', subtitle: 'Support', title: 'Customers'},
        ]);

        renderDialog();

        await userEvent.type(screen.getByPlaceholderText('Type a command or search...'), 'customers');
        await userEvent.keyboard('{ArrowDown}{Enter}');

        expect(navigateMock).toHaveBeenCalledTimes(1);
        expect(navigateMock).toHaveBeenCalledWith('/second');
    });

    it('matches the query against title and subtitle, not against the command id', async () => {
        registerCommands([
            {
                actions: [{to: '/automation/projects', type: 'navigate'}],
                id: 'navigation./automation/projects',
                subtitle: 'All projects',
                title: 'Go to Projects',
            },
        ]);

        renderDialog();

        const input = screen.getByPlaceholderText('Type a command or search...');

        await userEvent.type(input, 'navigation');

        expect(screen.queryByText('Go to Projects')).not.toBeInTheDocument();

        await userEvent.clear(input);
        await userEvent.type(input, 'all projects');

        expect(screen.getByText('Go to Projects')).toBeInTheDocument();
    });

    it('orders groups in a fixed order rather than alphabetically', () => {
        registerCommands([
            {
                actions: [{to: '/automation/workflows', type: 'navigate'}],
                group: 'Workflows',
                id: 'open.workflow',
                title: 'Open workflow',
            },
            {
                actions: [{to: '/automation/api-platform', type: 'navigate'}],
                group: 'API Platform',
                id: 'open.api-platform',
                title: 'Open API platform',
            },
            {
                actions: [{to: '/automation/projects', type: 'navigate'}],
                group: 'Navigation',
                id: 'nav.projects',
                title: 'Go to Projects',
            },
        ]);

        renderDialog();

        expectBefore(screen.getByText('Workflows'), screen.getByText('API Platform'));
        expectBefore(screen.getByText('API Platform'), screen.getByText('Navigation'));
    });

    it('places the Workflow Editor group above the ungrouped commands', () => {
        registerCommands([
            {actions: [{to: '/a', type: 'navigate'}], id: 'ungrouped', title: 'Ungrouped command'},
            {
                actions: [{run: () => {}, type: 'callback'}],
                group: 'Workflow Editor',
                id: 'workflowEditor.inputs',
                title: 'Open workflow inputs',
            },
        ]);

        renderDialog();

        expectBefore(screen.getByText('Workflow Editor'), screen.getByText('Commands'));
    });

    it('closes when a command is selected', async () => {
        registerCommands([
            {actions: [{to: '/automation/projects', type: 'navigate'}], id: 'nav.projects', title: 'Go to Projects'},
        ]);

        renderDialog();

        await userEvent.click(screen.getByText('Go to Projects'));

        expect(useCommandBarStore.getState().open).toBe(false);
    });

    it('pushes a sub-mode and swaps the placeholder', async () => {
        registerCommands([
            openWorkflowCommand(async () => [
                {
                    actions: [{to: WORKFLOW_RESULT_ROUTE, type: 'navigate'}],
                    id: 'resource.WORKFLOW.2',
                    title: 'My workflow',
                },
            ]),
        ]);

        renderDialog();

        await userEvent.click(screen.getByText('Open workflow'));

        expect(await screen.findByPlaceholderText('Search by workflow name...')).toBeInTheDocument();
        expect(await screen.findByText('My workflow')).toBeInTheDocument();
    });

    it('opens a sub-mode result and records it as a recent', async () => {
        registerCommands([
            openWorkflowCommand(async () => [
                {
                    actions: [{to: WORKFLOW_RESULT_ROUTE, type: 'navigate'}],
                    id: 'resource.WORKFLOW.2',
                    title: 'My workflow',
                },
            ]),
        ]);

        renderDialog();

        await userEvent.click(screen.getByText('Open workflow'));
        await userEvent.click(await screen.findByText('My workflow'));

        expect(navigateMock).toHaveBeenCalledWith(WORKFLOW_RESULT_ROUTE);
        expect(useCommandRecentsStore.getState().recentsByUserId['1'].map((recent) => recent.id)).toEqual([
            'resource.WORKFLOW.2',
        ]);
    });

    it('shows sub-mode results as the server returned them, without filtering them again', async () => {
        registerCommands([
            openWorkflowCommand(async () => [
                {
                    actions: [{to: WORKFLOW_RESULT_ROUTE, type: 'navigate'}],
                    id: 'resource.WORKFLOW.2',
                    title: 'Invoices',
                },
            ]),
        ]);

        renderDialog();

        await userEvent.click(screen.getByText('Open workflow'));
        await userEvent.type(screen.getByPlaceholderText('Search by workflow name...'), 'inv-2024');

        expect(await screen.findByText('Invoices')).toBeInTheDocument();
    });

    it('tells the user how many characters a sub-mode search needs', async () => {
        registerCommands([
            openWorkflowCommand(undefined, {
                children: {minQueryLength: 3, placeholder: 'Search by workflow name...', resolve: async () => []},
            }),
        ]);

        renderDialog();

        await userEvent.click(screen.getByText('Open workflow'));

        expect(await screen.findByText('Type at least 3 characters to search...')).toBeInTheDocument();
    });

    it('shows that a sub-mode search is running', async () => {
        registerCommands([openWorkflowCommand(() => new Promise<CommandType[]>(() => {}))]);

        renderDialog();

        await userEvent.click(screen.getByText('Open workflow'));

        expect(await screen.findByRole('status', {name: 'Searching'})).toBeInTheDocument();
    });

    it('shows that a sub-mode search is running while the previous results are listed', async () => {
        registerCommands([
            openWorkflowCommand(async (query) => [
                {
                    actions: [{to: '/result', type: 'navigate'}],
                    id: `result.${query}`,
                    title: `Result ${query || 'all'}`,
                },
            ]),
        ]);

        renderDialog();

        await userEvent.click(screen.getByText('Open workflow'));

        expect(await screen.findByText('Result all')).toBeInTheDocument();
        expect(screen.queryByRole('status', {name: 'Searching'})).not.toBeInTheDocument();

        await userEvent.keyboard('ab');

        expect(screen.getByText('Result all')).toBeInTheDocument();
        expect(screen.getByRole('status', {name: 'Searching'})).toBeInTheDocument();
        expect(await screen.findByText('Result ab')).toBeInTheDocument();
        expect(screen.queryByRole('status', {name: 'Searching'})).not.toBeInTheDocument();
    });

    it('tells the user when a sub-mode search failed', async () => {
        vi.spyOn(console, 'error').mockImplementation(() => {});

        registerCommands([
            openWorkflowCommand(async () => {
                throw new Error('network down');
            }),
        ]);

        renderDialog();

        await userEvent.click(screen.getByText('Open workflow'));

        expect(await screen.findByText('Search failed. Try again.')).toBeInTheDocument();
    });

    it('shows "No results found." instead of a blank group when a sub-mode search returns nothing', async () => {
        registerCommands([openWorkflowCommand()]);

        renderDialog();

        await userEvent.click(screen.getByText('Open workflow'));

        expect(await screen.findByPlaceholderText('Search by workflow name...')).toBeInTheDocument();
        expect(await screen.findByText('No results found.')).toBeInTheDocument();
    });

    it('pops the sub-mode when Backspace is pressed on an empty input', async () => {
        registerCommands([openWorkflowCommand()]);

        renderDialog();

        await userEvent.click(screen.getByText('Open workflow'));
        await userEvent.type(screen.getByPlaceholderText('Search by workflow name...'), '{backspace}');

        expect(useCommandBarStore.getState().stack).toHaveLength(0);
    });

    it('deletes a character instead of popping when Backspace is pressed on a non-empty query', async () => {
        registerCommands([openWorkflowCommand()]);

        renderDialog();

        await userEvent.click(screen.getByText('Open workflow'));

        const input = screen.getByPlaceholderText('Search by workflow name...');

        await userEvent.type(input, 'ab{backspace}');

        expect(useCommandBarStore.getState().stack).toHaveLength(1);
        expect(input).toHaveValue('a');
    });

    it('pops the sub-mode when Escape is pressed, leaving the dialog open and the input focused', async () => {
        registerCommands([openWorkflowCommand()]);

        renderDialog();

        await userEvent.click(screen.getByText('Open workflow'));
        await userEvent.keyboard('{Escape}');

        expect(useCommandBarStore.getState().stack).toHaveLength(0);
        expect(useCommandBarStore.getState().open).toBe(true);
        expect(screen.getByPlaceholderText('Type a command or search...')).toHaveFocus();
    });

    it('closes the dialog when Escape is pressed at the root', async () => {
        registerCommands([
            {actions: [{to: '/automation/projects', type: 'navigate'}], id: 'nav.projects', title: 'Go to Projects'},
        ]);

        renderDialog();

        await userEvent.keyboard('{Escape}');

        expect(useCommandBarStore.getState().open).toBe(false);
    });

    it('closes the whole palette (rather than popping) when clicking outside while nested', async () => {
        registerCommands([openWorkflowCommand()]);

        renderDialog();

        await userEvent.click(screen.getByText('Open workflow'));

        expect(await screen.findByPlaceholderText('Search by workflow name...')).toBeInTheDocument();

        const overlay = document.querySelector('[data-slot="dialog-overlay"]');

        expect(overlay).not.toBeNull();

        await userEvent.click(overlay!);

        expect(useCommandBarStore.getState().open).toBe(false);
    });

    it('keeps keyboard focus in the input after a sub-mode is opened with the mouse', async () => {
        registerCommands([openWorkflowCommand()]);

        renderDialog();

        await userEvent.click(screen.getByText('Open workflow'));

        const input = await screen.findByPlaceholderText('Search by workflow name...');

        expect(input).toHaveFocus();

        await userEvent.keyboard('{Backspace}');

        expect(useCommandBarStore.getState().stack).toHaveLength(0);
        expect(screen.getByPlaceholderText('Type a command or search...')).toHaveFocus();
    });

    it('renders recents first, above the registered commands', () => {
        addWorkflowRecent();

        registerCommands([
            openWorkflowCommand(),
            {
                actions: [{to: '/automation/projects', type: 'navigate'}],
                group: 'Navigation',
                id: 'nav.projects',
                title: 'Go to Projects',
            },
        ]);

        renderDialog();

        expectBefore(screen.getByText('Recent'), screen.getByText('Navigation'));
    });

    it('replays a recent command', async () => {
        addWorkflowRecent();

        registerCommands([openWorkflowCommand()]);

        renderDialog();

        await userEvent.click(screen.getByText('My workflow'));

        expect(navigateMock).toHaveBeenCalledWith(WORKFLOW_RESULT_ROUTE);
    });

    it('shows only the recents of the signed-in user', () => {
        addWorkflowRecent('2');

        registerCommands([openWorkflowCommand()]);

        renderDialog();

        expect(screen.queryByText('Recent')).not.toBeInTheDocument();
    });

    it('hides a recent whose originating command is not available', () => {
        addWorkflowRecent();

        renderDialog();

        expect(screen.queryByText('My workflow')).not.toBeInTheDocument();
    });

    it('shows a search result recent with the icon of the command it came from', async () => {
        addWorkflowRecent();

        registerCommands([openWorkflowWithIcon(ZapIcon)]);

        renderDialog();

        const row = (await screen.findByText('My workflow')).closest('[cmdk-item]');

        expect(row?.querySelector('svg')).toHaveClass('lucide-zap');
    });

    it('falls back to the generic arrow icon when the originating command has no icon', async () => {
        addWorkflowRecent();

        registerCommands([openWorkflowWithIcon()]);

        renderDialog();

        const row = (await screen.findByText('My workflow')).closest('[cmdk-item]');

        expect(row?.querySelector('svg')).toHaveClass('lucide-arrow-right');
    });

    it('resolves the icon from the live registry when the recorded command is still registered', async () => {
        addWorkflowRecent();

        registerCommands([
            {
                actions: [{to: WORKFLOW_RESULT_ROUTE, type: 'navigate'}],
                icon: DatabaseIcon,
                id: 'resource.WORKFLOW.2',
                title: 'My workflow',
            },
        ]);

        renderDialog();

        const rows = await screen.findAllByText('My workflow');
        const recentRow = rows[0].closest('[cmdk-item]');

        expect(recentRow?.querySelector('svg')).toHaveClass('lucide-database');
    });

    it('still shows a recent command after typing a query that matches its title', async () => {
        useCommandRecentsStore.getState().addRecent('1', {
            actions: [{to: '/automation/datatables/9', type: 'navigate'}],
            id: 'resource.DATA_TABLE.9',
            title: 'Customer data table',
        });

        registerCommands([openWorkflowCommand(undefined, {id: 'resource.open.DATA_TABLE', title: 'Open data table'})]);

        renderDialog();

        expect(screen.getByText('Customer data table')).toBeInTheDocument();

        await userEvent.type(screen.getByPlaceholderText('Type a command or search...'), 'customer');

        expect(screen.getByText('Customer data table')).toBeInTheDocument();
    });

    it('does not render the Recent group inside a sub-mode', async () => {
        addWorkflowRecent();

        registerCommands([openWorkflowCommand()]);

        renderDialog();

        expect(screen.getByText('Recent')).toBeInTheDocument();

        await userEvent.click(screen.getByText('Open workflow'));

        expect(await screen.findByPlaceholderText('Search by workflow name...')).toBeInTheDocument();
        expect(screen.queryByText('Recent')).not.toBeInTheDocument();
    });

    it('hides recents that came from commands of the other platform mode', () => {
        addWorkflowRecent();
        useCommandRecentsStore.getState().addRecent('1', {
            actions: [{to: '/embedded/integrations', type: 'navigate'}],
            id: 'navigation./embedded/integrations',
            title: 'Go to Integrations',
        });

        registerCommands([
            {
                actions: [{to: '/embedded/integrations', type: 'navigate'}],
                group: 'Navigation',
                id: 'navigation./embedded/integrations',
                title: 'Go to Integrations',
            },
        ]);

        renderDialog('/embedded/integrations');

        expect(screen.getAllByText('Go to Integrations')).toHaveLength(2);
        expect(screen.queryByText('My workflow')).not.toBeInTheDocument();
    });

    it('shows the formatted shortcut on a command row', () => {
        vi.spyOn(window.navigator, 'platform', 'get').mockReturnValue('MacIntel');

        registerCommands([
            {
                actions: [{to: '/run', type: 'navigate'}],
                id: 'run',
                shortcut: {chords: ['mod+enter']},
                title: 'Run workflow',
            },
        ]);

        renderDialog();

        expect(screen.getByText('Run workflow').closest('[cmdk-item]')).toHaveTextContent('⌘ ↵');
    });

    it('shortens the subtitle before the title, and neither pushes the shortcut out', () => {
        registerCommands([
            {
                actions: [{to: '/copy', type: 'navigate'}],
                id: 'copy',
                shortcut: {chords: ['d']},
                subtitle: 'A long node description',
                title: 'Copy node',
            },
        ]);

        renderDialog();

        expect(screen.getByText('A long node description')).toHaveClass('min-w-0', 'shrink-99999', 'truncate');
        expect(screen.getByText('Copy node')).toHaveClass('min-w-0', 'truncate');
        expect(screen.getByText('Copy node')).not.toHaveClass('shrink-0');
        expect(screen.getByText('D')).toHaveClass('shrink-0');
    });

    it('shows no shortcut for a command without one', () => {
        registerCommands([{actions: [{to: '/run', type: 'navigate'}], id: 'run', title: 'Run workflow'}]);

        renderDialog();

        expect(document.querySelector('[data-slot="command-shortcut"]')).toBeNull();
    });

    it('places the Node and Workflow Editor groups first, below the recents', () => {
        addWorkflowRecent();

        registerCommands([
            openWorkflowCommand(undefined, {group: 'Workflows'}),
            {actions: [{to: '/other', type: 'navigate'}], id: 'other', title: 'Other command'},
            {
                actions: [{to: '/editor', type: 'navigate'}],
                group: 'Workflow Editor',
                id: 'editor',
                title: 'Editor command',
            },
            {actions: [{to: '/node', type: 'navigate'}], group: 'Node', id: 'node', title: 'Node command'},
        ]);

        renderDialog();

        const headings = [...document.querySelectorAll('[cmdk-group-heading]')].map((heading) => heading.textContent);

        expect(headings).toEqual(['Recent', 'Node', 'Workflow Editor', 'Workflows', 'Commands']);
    });

    describe('root search', () => {
        const workflowResult: CommandType = {
            actions: [{to: WORKFLOW_RESULT_ROUTE, type: 'navigate'}],
            group: 'Workflows',
            id: 'resource.WORKFLOW.2',
            subtitle: 'Acme',
            title: 'Send invoice',
        };

        const registerSearch = (search: CommandSourceI['search'], commands: CommandType[] = []) =>
            registerCommandSource({getCommands: () => commands, id: 'test', search});

        const typeQuery = (query: string) =>
            userEvent.type(screen.getByPlaceholderText('Type a command or search...'), query);

        it('shows resources while typing, without opening a sub-mode', async () => {
            const search = vi.fn(async () => [workflowResult]);

            registerSearch(search);
            renderDialog();

            await typeQuery('acme');

            expect(await screen.findByText('Send invoice')).toBeInTheDocument();
            expect(screen.getByText('Workflows')).toBeInTheDocument();
            expect(useCommandBarStore.getState().stack).toHaveLength(0);
            expect(search).toHaveBeenLastCalledWith('acme', expect.any(AbortSignal), expect.anything());
        });

        it('keeps a result the server matched on text that is not displayed', async () => {
            registerSearch(async () => [workflowResult]);
            renderDialog();

            await typeQuery('zzz');

            expect(await screen.findByText('Send invoice')).toBeInTheDocument();
        });

        it('selects the first result, so Enter opens it instead of a weaker command match', async () => {
            registerSearch(
                async () => [workflowResult],
                [{actions: [{to: '/other', type: 'navigate'}], group: 'Navigation', id: 'nav', title: 'Acme settings'}]
            );
            renderDialog();

            await typeQuery('acme');
            await screen.findByText('Send invoice');
            await waitFor(() =>
                expect(screen.getByRole('option', {name: /Send invoice/})).toHaveAttribute('aria-selected', 'true')
            );
            await userEvent.keyboard('{Enter}');

            expect(navigateMock).toHaveBeenCalledWith(WORKFLOW_RESULT_ROUTE);
        });

        it('keeps the selection the user moved to when results arrive', async () => {
            let resolveSearch: (commands: CommandType[]) => void = () => {};

            const search = vi.fn(() => new Promise<CommandType[]>((resolve) => (resolveSearch = resolve)));

            registerSearch(search, [
                {actions: [{to: '/first', type: 'navigate'}], id: 'first', title: 'Acme first'},
                {actions: [{to: '/second', type: 'navigate'}], id: 'second', title: 'Acme second'},
            ]);
            renderDialog();

            await typeQuery('acme');
            await userEvent.keyboard('{ArrowDown}');
            await waitFor(() => expect(search).toHaveBeenCalled());

            resolveSearch([workflowResult]);

            await screen.findByText('Send invoice');
            await userEvent.keyboard('{Enter}');

            expect(navigateMock).toHaveBeenCalledWith('/second');
        });

        it('hides the results of the previous query while the next search runs', async () => {
            registerSearch((query) =>
                query === 'acme' ? Promise.resolve([workflowResult]) : new Promise<CommandType[]>(() => {})
            );
            renderDialog();

            await typeQuery('acme');

            expect(await screen.findByText('Send invoice')).toBeInTheDocument();

            await userEvent.clear(screen.getByPlaceholderText('Type a command or search...'));
            await typeQuery('support');

            expect(screen.queryByText('Send invoice')).not.toBeInTheDocument();
            expect(screen.getByRole('status', {name: 'Searching'})).toBeInTheDocument();
        });

        it('does not search below two characters', async () => {
            const search = vi.fn(async () => [workflowResult]);

            registerSearch(search);
            renderDialog();

            await typeQuery('a ');

            expect(await screen.findByText('No results found.')).toBeInTheDocument();
            expect(search).not.toHaveBeenCalled();
        });

        it('shows that the search is running, then that nothing was found', async () => {
            registerSearch(async () => []);
            renderDialog();

            await typeQuery('acme');

            expect(screen.getByRole('status', {name: 'Searching'})).toBeInTheDocument();
            expect(screen.queryByText('No results found.')).not.toBeInTheDocument();
            expect(await screen.findByText('No results found.')).toBeInTheDocument();
        });

        it('shows that the search is running while commands already match', async () => {
            let resolveSearch: (commands: CommandType[]) => void = () => {};

            const search = vi.fn(() => new Promise<CommandType[]>((resolve) => (resolveSearch = resolve)));

            registerSearch(search, [
                {actions: [{to: '/other', type: 'navigate'}], group: 'Navigation', id: 'nav', title: 'Acme settings'},
            ]);
            renderDialog();

            expect(screen.queryByRole('status', {name: 'Searching'})).not.toBeInTheDocument();

            await typeQuery('acme');

            expect(screen.getByText('Acme settings')).toBeInTheDocument();
            expect(screen.getAllByRole('status', {name: 'Searching'})).toHaveLength(1);

            await waitFor(() => expect(search).toHaveBeenCalled());

            expect(screen.getAllByRole('status', {name: 'Searching'})).toHaveLength(1);

            resolveSearch([workflowResult]);

            expect(await screen.findByText('Send invoice')).toBeInTheDocument();
            expect(screen.queryByRole('status', {name: 'Searching'})).not.toBeInTheDocument();
        });

        it('tells the user when the search failed', async () => {
            vi.spyOn(console, 'error').mockImplementation(() => {});

            registerSearch(async () => {
                throw new Error('network down');
            });
            renderDialog();

            await typeQuery('acme');

            expect(await screen.findByText('Search failed. Try again.')).toBeInTheDocument();
        });

        it('shows a recent that is also a result only once', async () => {
            addWorkflowRecent();

            registerSearch(async () => [{...workflowResult, title: 'My workflow'}], [openWorkflowCommand()]);
            renderDialog();

            await typeQuery('my workflow');

            await waitFor(() => expect(screen.queryByText('Recent')).not.toBeInTheDocument());

            expect(screen.getAllByText('My workflow')).toHaveLength(1);
        });
    });
});
