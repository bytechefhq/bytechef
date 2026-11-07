import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import useCopilotPostTurnRegistry from '@/shared/components/copilot/stores/useCopilotPostTurnRegistry';
import {Source, useCopilotStore} from '@/shared/components/copilot/stores/useCopilotStore';
import {applicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {render, screen, userEvent, within} from '@/shared/util/test-utils';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {ReactNode} from 'react';
import {MemoryRouter, Route, Routes} from 'react-router-dom';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import KnowledgeBase2 from '../KnowledgeBase2';

const DOCUMENTS = [
    {
        chunks: [{id: 'c1'}],
        createdDate: Date.parse('2026-11-23T10:00:00Z'),
        document: {extension: 'md', mimeType: 'text/markdown', name: 'Temeljenje.docx.md'},
        id: 'd1',
        name: 'Temeljenje.docx.md',
        status: 2,
    },
    {
        chunks: [{id: 'c2'}, {id: 'c3'}, {id: 'c4'}],
        createdDate: Date.parse('2026-11-20T10:00:00Z'),
        document: {extension: 'pdf', mimeType: 'application/pdf', name: 'Annual report.pdf'},
        id: 'd2',
        name: 'Annual report.pdf',
        status: 2,
    },
    {
        chunks: [],
        createdDate: Date.parse('2026-11-25T10:00:00Z'),
        document: {extension: 'txt', mimeType: 'text/plain', name: 'Pricing.txt'},
        id: 'd3',
        name: 'Pricing.txt',
        status: 1,
    },
];

const KNOWLEDGE_BASE = {
    description: 'Construction specs',
    documents: DOCUMENTS,
    id: '1051',
    maxChunkSize: 1024,
    minChunkSizeChars: 1,
    name: 'LID-sim',
    overlap: 200,
};

const hoisted = vi.hoisted(() => ({
    embeddingState: {embeddingActive: true, isLoading: false},
    knowledgeBaseState: {} as Record<string, unknown>,
}));

vi.mock('@/pages/automation/knowledge-base/hooks/useKnowledgeBase', () => ({
    default: () => hoisted.knowledgeBaseState,
}));

vi.mock('@/pages/automation/knowledge-bases/components/hooks/useKnowledgeBaseEmbeddingActive', () => ({
    default: () => hoisted.embeddingState,
}));

vi.mock('@/pages/automation/knowledge-base/components/hooks/useKnowledgeBaseLeftSidebarNav', () => ({
    default: () => ({
        currentKnowledgeBaseId: '1051',
        isLoading: false,
        knowledgeBases: [
            {id: '1051', name: 'LID-sim'},
            {id: '1052', name: 'Contracts'},
        ],
    }),
}));

vi.mock('@/pages/automation/knowledge-base/components/hooks/useKnowledgeBasesListPath', () => ({
    default: () => '/automation/knowledge-bases2',
}));

vi.mock(
    '@/pages/automation/knowledge-base/components/knowledge-base-document-list/hooks/useKnowledgeBaseDocumentList',
    () => ({
        default: () => ({getRemainingTagsForDocument: () => [], getTagsForDocument: () => []}),
    })
);

vi.mock(
    '@/pages/automation/knowledge-base/components/knowledge-base-document-list/hooks/useKnowledgeBaseDocumentListItemDeleteDialog',
    () => ({
        default: () => ({handleClose: vi.fn(), handleConfirm: vi.fn(), isPending: false, open: false}),
    })
);

vi.mock(
    '@/pages/automation/knowledge-base/components/knowledge-base-document-list/hooks/useKnowledgeBaseDocumentStatusPolling',
    () => ({
        default: () => ({status: undefined}),
    })
);

vi.mock(
    '@/pages/automation/knowledge-base/components/knowledge-base-document-list/hooks/useKnowledgeBaseDocumentListItemTagList',
    () => ({
        default: () => ({convertedRemainingTags: [], convertedTags: [], updateTagsMutation: {}}),
    })
);

vi.mock('@/shared/components/TagList', () => ({default: () => null}));

vi.mock(
    '@/pages/automation/knowledge-base/components/knowledge-base-document-list/KnowledgeBaseDocumentListItemDropdownMenu',
    () => ({
        default: ({documentId}: {documentId: string}) => <button aria-label={`Document ${documentId} actions`} />,
    })
);

vi.mock(
    '@/pages/automation/knowledge-base/components/knowledge-base-document-list/KnowledgeBaseDocumentChunkList',
    () => ({
        default: ({documentName}: {documentName: string}) => <p>{`Chunks of ${documentName}`}</p>,
    })
);

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<object>()),
    useKnowledgeBaseDocumentChunksQuery: () => ({data: {knowledgeBaseDocumentChunks: []}, isLoading: false}),
}));

vi.mock('@/pages/automation/knowledge-base/components/UploadKnowledgeBaseDocumentDialog', () => ({
    default: ({trigger}: {trigger?: ReactNode}) => <>{trigger}</>,
}));

vi.mock('@/pages/automation/knowledge-base/components/KnowledgeBaseDropdownMenu', () => ({
    default: () => <button aria-label="More Knowledge Base Actions" />,
}));

vi.mock('@/pages/automation/knowledge-base/components/KnowledgeBaseSearchInterface', () => ({
    default: () => <p>Search interface</p>,
}));

vi.mock('@/pages/automation/knowledge-bases/components/CreateKnowledgeBaseDialog', () => ({
    default: ({trigger}: {trigger?: ReactNode}) => <>{trigger}</>,
}));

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

const renderPage = () =>
    render(
        <QueryClientProvider client={new QueryClient({defaultOptions: {queries: {retry: false}}})}>
            <TooltipProvider>
                <MemoryRouter initialEntries={['/automation/knowledge-bases2/1051']}>
                    <Routes>
                        <Route element={<KnowledgeBase2 />} path="/automation/knowledge-bases2/:id" />
                    </Routes>
                </MemoryRouter>
            </TooltipProvider>
        </QueryClientProvider>
    );

const getRowIds = () =>
    within(screen.getByRole('list', {name: 'Documents'}))
        .getAllByRole('listitem')
        .map((row) => row.getAttribute('data-document-id'));

describe('KnowledgeBase2', () => {
    beforeEach(() => {
        hoisted.embeddingState = {embeddingActive: true, isLoading: false};
        hoisted.knowledgeBaseState = {
            documents: DOCUMENTS,
            error: null,
            isLoading: false,
            knowledgeBase: KNOWLEDGE_BASE,
            knowledgeBaseId: '1051',
        };
    });

    it('puts the knowledge base facts in the header instead of a card', () => {
        renderPage();

        expect(screen.getByRole('heading', {name: 'LID-sim'})).toBeInTheDocument();
        expect(screen.getByText('3 documents · 1024 chunk size · 200 overlap')).toBeInTheDocument();
        expect(screen.getByRole('link', {name: 'Knowledge Bases'})).toHaveAttribute(
            'href',
            '/automation/knowledge-bases2'
        );
        expect(screen.getByRole('button', {name: 'Upload'})).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'More Knowledge Base Actions'})).toBeInTheDocument();
    });

    it('opens the Copilot for the knowledge base of the page', async () => {
        applicationInfoStore.setState((state) => ({ai: {...state.ai, copilot: {...state.ai.copilot, enabled: true}}}));

        renderPage();

        await userEvent.click(screen.getByRole('button', {name: 'Ask Copilot'}));

        expect(useCopilotStore.getState().context).toMatchObject({
            parameters: {knowledgeBaseId: '1051'},
            source: Source.KNOWLEDGE_BASE,
        });
    });

    it('refreshes the knowledge base after a Copilot turn', () => {
        const invalidateQueriesSpy = vi.spyOn(QueryClient.prototype, 'invalidateQueries').mockResolvedValue();

        renderPage();

        useCopilotPostTurnRegistry.getState().runFor(Source.KNOWLEDGE_BASE);

        expect(invalidateQueriesSpy.mock.calls.map(([filters]) => filters?.queryKey)).toEqual([
            ['knowledgeBase'],
            ['knowledgeBases'],
        ]);

        invalidateQueriesSpy.mockRestore();
    });

    it('lists the documents by name, one line each', () => {
        renderPage();

        expect(getRowIds()).toEqual(['d2', 'd3', 'd1']);

        const firstRow = within(screen.getByRole('list', {name: 'Documents'})).getAllByRole('listitem')[0];

        expect(within(firstRow).getByText('Annual report.pdf')).toBeInTheDocument();
        expect(within(firstRow).getByText('3 chunks')).toBeInTheDocument();
        expect(within(firstRow).getByText('Nov 20, 2026')).toBeInTheDocument();
        expect(within(firstRow).queryByText('Ready')).not.toBeInTheDocument();
    });

    it('shows a status only for a document that is not ready yet', () => {
        renderPage();

        const processingRow = screen
            .getAllByRole('listitem')
            .find((row) => row.getAttribute('data-document-id') === 'd3')!;

        expect(within(processingRow).getByText('Processing')).toBeInTheDocument();
    });

    it('sorts by chunk count from the column header', async () => {
        renderPage();

        await userEvent.click(screen.getByRole('button', {name: /^Chunks: sort/}));

        expect(getRowIds()).toEqual(['d2', 'd1', 'd3']);
    });

    it('filters the documents by name', async () => {
        renderPage();

        await userEvent.type(screen.getByRole('searchbox', {name: 'Search documents'}), 'pricing');

        expect(await screen.findByText('Pricing.txt')).toBeInTheDocument();
        expect(getRowIds()).toEqual(['d3']);
    });

    it('opens a document to show its chunks', async () => {
        renderPage();

        const toggle = screen.getByRole('button', {name: 'Show chunks of Annual report.pdf'});

        await userEvent.click(toggle);

        expect(toggle).toHaveAttribute('aria-expanded', 'true');
        expect(screen.getByText('Chunks of Annual report.pdf')).toBeInTheDocument();
    });

    it('switches from the documents to the test search', async () => {
        renderPage();

        await userEvent.click(screen.getByRole('radio', {name: 'Search'}));

        expect(screen.getByText('Search interface')).toBeInTheDocument();
        expect(screen.queryByRole('list', {name: 'Documents'})).not.toBeInTheDocument();
    });

    it('links the other knowledge bases in the sidebar to the redesigned page', () => {
        renderPage();

        expect(
            within(screen.getByRole('navigation', {name: 'Sidebar'})).getByRole('link', {name: 'Contracts'})
        ).toHaveAttribute('href', '/automation/knowledge-bases2/1052');
    });

    it('asks for a first upload when there are no documents', () => {
        hoisted.knowledgeBaseState = {
            ...hoisted.knowledgeBaseState,
            documents: [],
            knowledgeBase: {...KNOWLEDGE_BASE, documents: []},
        };

        renderPage();

        expect(screen.getByText('No documents yet')).toBeInTheDocument();
        expect(screen.getAllByRole('button', {name: 'Upload'}).length).toBeGreaterThan(0);
    });

    it('asks for an embedding model when none is active', () => {
        hoisted.embeddingState = {embeddingActive: false, isLoading: false};

        renderPage();

        expect(screen.getByText('Turn on an embedding model')).toBeInTheDocument();
        expect(screen.getByTestId('layout-container')).toHaveAttribute('data-left-sidebar-hidden', 'true');
    });

    it('shows placeholders while loading', () => {
        hoisted.knowledgeBaseState = {...hoisted.knowledgeBaseState, isLoading: true, knowledgeBase: undefined};

        renderPage();

        expect(screen.getByTestId('list-header-skeleton')).toBeInTheDocument();
        expect(screen.getByLabelText('Loading documents')).toHaveAttribute('aria-busy', 'true');
    });
});
