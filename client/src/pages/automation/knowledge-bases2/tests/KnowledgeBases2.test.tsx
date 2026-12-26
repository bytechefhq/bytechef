import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {render, screen, userEvent, within} from '@/shared/util/test-utils';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {ReactNode} from 'react';
import {MemoryRouter, Route, Routes} from 'react-router-dom';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import KnowledgeBases2 from '../KnowledgeBases2';

const KNOWLEDGE_BASES = [
    {
        description: 'Everything support has written',
        id: '1',
        lastModifiedDate: Date.parse('2026-04-01T10:00:00Z'),
        maxChunkSize: 1000,
        name: 'Support articles',
        overlap: 50,
    },
    {
        id: '2',
        lastModifiedDate: Date.parse('2026-03-01T10:00:00Z'),
        maxChunkSize: 400,
        name: 'Contracts',
        overlap: 0,
    },
    {
        id: '3',
        lastModifiedDate: Date.parse('2026-02-01T10:00:00Z'),
        maxChunkSize: 2000,
        name: 'Product docs',
        overlap: 100,
    },
];

const hoisted = vi.hoisted(() => ({
    embeddingState: {embeddingActive: true, isLoading: false},
    hasScope: true,
    knowledgeBasesState: {} as Record<string, unknown>,
    sidebarState: {} as Record<string, unknown>,
}));

vi.mock('@/shared/hooks/useHasWorkspaceScope', () => ({
    useHasWorkspaceScope: () => hoisted.hasScope,
}));

vi.mock('@/pages/automation/knowledge-bases/components/hooks/useKnowledgeBases', () => ({
    default: () => hoisted.knowledgeBasesState,
}));

vi.mock('@/pages/automation/knowledge-bases/components/hooks/useKnowledgeBasesLeftSidebarNav', () => ({
    default: () => hoisted.sidebarState,
}));

vi.mock('@/pages/automation/knowledge-bases/components/hooks/useKnowledgeBaseEmbeddingActive', () => ({
    default: () => hoisted.embeddingState,
}));

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<object>()),
    useKnowledgeBaseStorageUsageQuery: () => ({data: undefined}),
}));

vi.mock('@/pages/automation/knowledge-bases/components/CreateKnowledgeBaseDialog', () => ({
    default: ({claimsCreateIntent, trigger}: {claimsCreateIntent?: boolean; trigger?: ReactNode}) => (
        <span data-claims-create-intent={String(Boolean(claimsCreateIntent))}>{trigger}</span>
    ),
}));

vi.mock('@/pages/automation/knowledge-bases/components/knowledge-base-list/KnowledgeBaseListItemTagList', () => ({
    default: () => null,
}));

vi.mock('@/pages/automation/knowledge-bases/components/knowledge-base-list/KnowledgeBaseListItemDeleteDialog', () => ({
    default: () => null,
}));

vi.mock('@/pages/automation/knowledge-base/components/EditKnowledgeBaseDialog', () => ({default: () => null}));

vi.mock('@/shared/layout/LayoutContainer', () => ({
    default: ({
        children,
        header,
        leftSidebarBody,
        leftSidebarHidden,
    }: {
        children: ReactNode;
        header: ReactNode;
        leftSidebarBody?: ReactNode;
        leftSidebarHidden?: boolean;
    }) => (
        <div data-left-sidebar-hidden={String(!!leftSidebarHidden)} data-testid="layout-container">
            {header}

            <nav aria-label="Sidebar">{leftSidebarBody}</nav>

            {children}
        </div>
    ),
}));

const renderPage = (initialEntry = '/automation/knowledge-bases2') =>
    render(
        <QueryClientProvider client={new QueryClient({defaultOptions: {queries: {retry: false}}})}>
            <TooltipProvider>
                <MemoryRouter initialEntries={[initialEntry]}>
                    <Routes>
                        <Route element={<KnowledgeBases2 />} path="/automation/knowledge-bases2" />

                        <Route element={<p>Knowledge base page</p>} path="/automation/knowledge-bases2/:id" />
                    </Routes>
                </MemoryRouter>
            </TooltipProvider>
        </QueryClientProvider>
    );

const getRowIds = () =>
    within(screen.getByRole('list', {name: 'Knowledge bases'}))
        .getAllByRole('listitem')
        .map((row) => row.getAttribute('data-knowledge-base-id'));

describe('KnowledgeBases2', () => {
    beforeEach(() => {
        hoisted.hasScope = true;

        hoisted.embeddingState = {embeddingActive: true, isLoading: false};
        hoisted.knowledgeBasesState = {
            allTags: [{id: '7', name: 'support'}],
            error: null,
            filteredKnowledgeBases: KNOWLEDGE_BASES,
            isLoading: false,
            knowledgeBases: KNOWLEDGE_BASES,
            tagId: undefined,
            tagsByKnowledgeBaseData: [],
        };
        hoisted.sidebarState = {isLoading: false, tagId: null, tags: [{id: '7', name: 'support'}]};
    });

    it('hides the create button from a member who may not create a knowledge base', () => {
        hoisted.hasScope = false;

        renderPage();

        expect(screen.queryByRole('button', {name: 'New Knowledge Base'})).not.toBeInTheDocument();
    });

    it('lets the header create dialog claim the create knowledge base command', () => {
        renderPage();

        expect(screen.getByRole('button', {name: 'New Knowledge Base'}).parentElement).toHaveAttribute(
            'data-claims-create-intent',
            'true'
        );
    });

    it('lists the knowledge bases by name with their chunking', () => {
        renderPage();

        expect(screen.getByRole('heading', {name: /All knowledge bases/})).toHaveTextContent('3');
        expect(getRowIds()).toEqual(['2', '3', '1']);
        expect(screen.getByText('1000 · 50 overlap')).toBeInTheDocument();
        expect(screen.getByText('400 · no overlap')).toBeInTheDocument();
    });

    it('sorts by chunk size from the column header', async () => {
        renderPage();

        await userEvent.click(screen.getByRole('button', {name: /^Chunking: sort/}));

        expect(getRowIds()).toEqual(['3', '1', '2']);
    });

    it('links a name to its knowledge base and opens it when the row is clicked', async () => {
        renderPage();

        expect(screen.getByRole('link', {name: 'Contracts'})).toHaveAttribute('href', '/automation/knowledge-bases2/2');

        await userEvent.click(screen.getByText('400 · no overlap'));

        expect(screen.getByText('Knowledge base page')).toBeInTheDocument();
    });

    it('offers sorting, search and a new knowledge base in the header', () => {
        renderPage();

        const header = screen.getByRole('searchbox', {name: 'Search knowledge bases'}).closest('header');

        expect(header).not.toBeNull();
        expect(within(header!).getByRole('button', {name: /^Sort by Name/})).toBeInTheDocument();
        expect(within(header!).getByRole('button', {name: 'New Knowledge Base'})).toBeInTheDocument();
    });

    it('lets the sidebar go back to every knowledge base from a tag', () => {
        renderPage('/automation/knowledge-bases2?tagId=7');

        const sidebar = screen.getByRole('navigation', {name: 'Sidebar'});

        expect(within(sidebar).getByRole('link', {name: 'All Knowledge Bases'})).toHaveAttribute(
            'href',
            '/automation/knowledge-bases2'
        );
        expect(within(sidebar).getByRole('link', {name: /support/})).toHaveAttribute(
            'href',
            '/automation/knowledge-bases2?tagId=7'
        );
    });

    it('titles the page with the tag chosen in the sidebar', () => {
        hoisted.knowledgeBasesState.tagId = '7';

        renderPage('/automation/knowledge-bases2?tagId=7');

        expect(screen.getByRole('heading', {name: /Tagged “support”/})).toBeInTheDocument();
    });

    it('shows header and list placeholders while the list or the embedding check is loading', () => {
        hoisted.embeddingState = {embeddingActive: true, isLoading: true};

        renderPage();

        expect(screen.getByTestId('list-header-skeleton')).toBeInTheDocument();
        expect(screen.getByLabelText('Loading knowledge bases')).toHaveAttribute('aria-busy', 'true');
    });

    it('hides the sidebar and walks through the first knowledge base when there are none', () => {
        hoisted.knowledgeBasesState.knowledgeBases = [];
        hoisted.knowledgeBasesState.filteredKnowledgeBases = [];

        renderPage();

        expect(screen.getByTestId('layout-container')).toHaveAttribute('data-left-sidebar-hidden', 'true');
        expect(screen.getByText('Create your first knowledge base')).toBeInTheDocument();
    });

    it('asks for an embedding model when the environment has none', () => {
        hoisted.embeddingState = {embeddingActive: false, isLoading: false};

        renderPage();

        expect(screen.getByText('Turn on an embedding model')).toBeInTheDocument();
        expect(screen.queryByRole('list', {name: 'Knowledge bases'})).not.toBeInTheDocument();
        expect(screen.getByTestId('layout-container')).toHaveAttribute('data-left-sidebar-hidden', 'true');
    });

    it('tells a tag that matched nothing apart from a first run', () => {
        hoisted.knowledgeBasesState.tagId = '7';
        hoisted.knowledgeBasesState.filteredKnowledgeBases = [];

        renderPage('/automation/knowledge-bases2?tagId=7');

        expect(screen.getByText('No matching knowledge bases')).toBeInTheDocument();
        expect(screen.getByTestId('layout-container')).toHaveAttribute('data-left-sidebar-hidden', 'false');
    });
});
