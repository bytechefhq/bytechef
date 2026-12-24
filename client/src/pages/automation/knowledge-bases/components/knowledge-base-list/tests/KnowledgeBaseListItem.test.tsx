import {render, resetAll, screen, userEvent, windowResizeObserver} from '@/shared/util/test-utils';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import KnowledgeBaseListItem from '../KnowledgeBaseListItem';

const hoistedScope = vi.hoisted(() => ({grantedScopes: [] as string[]}));

vi.mock('@/shared/hooks/useHasWorkspaceScope', () => ({
    useHasWorkspaceScope: (_workspaceId: number | undefined, scope: string) =>
        hoistedScope.grantedScopes.includes(scope),
}));

const hoisted = vi.hoisted(() => {
    return {
        edition: 'EE',
        environmentsResult: {
            data: {
                environments: [
                    {id: '0', name: 'Development'},
                    {id: '2', name: 'Production'},
                ],
            },
        } as {data: {environments: {id: string; name: string}[]} | undefined},
        handleCloseDeleteDialog: vi.fn(),
        handleEditClick: vi.fn(),
        handleEditDialogOpenChange: vi.fn(),
        handleKnowledgeBaseClick: vi.fn(),
        handleShowDeleteDialog: vi.fn(),
        handleTagListClick: vi.fn(),
        mockUseKnowledgeBaseListItem: vi.fn(),
        promotionDialogProps: [] as Record<string, unknown>[],
    };
});

vi.mock('@/shared/middleware/graphql', async (importOriginal) => {
    const actual = await importOriginal<typeof import('@/shared/middleware/graphql')>();

    return {
        ...actual,
        useEnvironmentsQuery: () => hoisted.environmentsResult,
    };
});

vi.mock('@/shared/stores/useApplicationInfoStore', () => ({
    useApplicationInfoStore: (selector: (state: Record<string, unknown>) => unknown) =>
        selector({application: {edition: hoisted.edition}}),
}));

vi.mock('@/shared/stores/useEnvironmentStore', () => ({
    useEnvironmentStore: (selector: (state: Record<string, unknown>) => unknown) => selector({currentEnvironmentId: 0}),
}));

vi.mock('@/ee/shared/components/environment-promotion/EnvironmentPromotionDialog', () => ({
    default: (props: Record<string, unknown>) => {
        hoisted.promotionDialogProps.push(props);

        return <div data-testid="environment-promotion-dialog" />;
    },
}));

vi.mock('../hooks/useKnowledgeBaseListItem', () => ({
    default: hoisted.mockUseKnowledgeBaseListItem,
}));

vi.mock('../KnowledgeBaseListItemDeleteDialog', () => ({
    default: ({open}: {open: boolean}) => (open ? <div data-testid="delete-dialog">Delete Dialog</div> : null),
}));

vi.mock('../KnowledgeBaseListItemTagList', () => ({
    default: ({knowledgeBaseId}: {knowledgeBaseId: string}) => (
        <div data-testid={`tag-list-${knowledgeBaseId}`}>Tag List</div>
    ),
}));

vi.mock('@/pages/automation/knowledge-base/components/EditKnowledgeBaseDialog', () => ({
    default: ({open}: {open: boolean}) => (open ? <div data-testid="edit-dialog">Edit Dialog</div> : null),
}));

vi.mock('@/components/Button/Button', () => ({
    default: ({
        'aria-label': ariaLabel,
        icon,
        onClick,
    }: {
        'aria-label'?: string;
        icon?: React.ReactNode;
        onClick?: () => void;
        size?: string;
        variant?: string;
    }) => (
        <button aria-label={ariaLabel} onClick={onClick}>
            {icon}
        </button>
    ),
}));

vi.mock('@/components/DropdownMenu/DropdownMenu', () => ({
    DropdownMenu: ({children}: {children: React.ReactNode}) => <div data-testid="dropdown-menu">{children}</div>,
    DropdownMenuContent: ({children}: {children: React.ReactNode}) => (
        <div data-testid="dropdown-content">{children}</div>
    ),
    DropdownMenuItem: ({
        children,
        icon,
        label,
        onClick,
    }: {
        children?: React.ReactNode;
        icon?: React.ReactNode;
        label?: string;
        onClick?: () => void;
    }) => (
        <button data-testid="dropdown-item" onClick={onClick}>
            {icon}

            {label ?? children}
        </button>
    ),
    DropdownMenuSeparator: () => <hr />,
    DropdownMenuTrigger: ({
        children,
        onClick,
    }: {
        asChild?: boolean;
        children: React.ReactNode;
        onClick?: (e: React.MouseEvent) => void;
    }) => (
        <div data-testid="dropdown-trigger" onClick={onClick}>
            {children}
        </div>
    ),
}));

vi.mock('@/components/Tooltip/Tooltip', () => ({
    Tooltip: ({children}: {children: React.ReactNode}) => <div>{children}</div>,
    TooltipContent: ({children}: {children: React.ReactNode}) => <div data-testid="tooltip-content">{children}</div>,
    TooltipTrigger: ({children}: {children: React.ReactNode}) => <div data-testid="tooltip-trigger">{children}</div>,
}));

const mockKnowledgeBase = {
    description: 'Test description',
    id: 'kb-1',
    lastModifiedDate: '2024-01-15T10:30:00Z',
    maxChunkSize: 1024,
    name: 'Test KB',
    overlap: 200,
};

const mockTags = [
    {id: '1', name: 'Tag 1'},
    {id: '2', name: 'Tag 2'},
];

const mockRemainingTags = [{id: '3', name: 'Tag 3'}];

const defaultMockReturn = {
    handleCloseDeleteDialog: hoisted.handleCloseDeleteDialog,
    handleEditClick: hoisted.handleEditClick,
    handleEditDialogOpenChange: hoisted.handleEditDialogOpenChange,
    handleKnowledgeBaseClick: hoisted.handleKnowledgeBaseClick,
    handleShowDeleteDialog: hoisted.handleShowDeleteDialog,
    handleTagListClick: hoisted.handleTagListClick,
    showDeleteDialog: false,
    showEditDialog: false,
};

beforeEach(() => {
    hoistedScope.grantedScopes = ['KNOWLEDGE_BASE_CREATE', 'KNOWLEDGE_BASE_DELETE', 'KNOWLEDGE_BASE_EDIT'];

    windowResizeObserver();
    hoisted.edition = 'EE';
    hoisted.promotionDialogProps = [];
    hoisted.environmentsResult = {
        data: {
            environments: [
                {id: '0', name: 'Development'},
                {id: '2', name: 'Production'},
            ],
        },
    };
    hoisted.mockUseKnowledgeBaseListItem.mockReturnValue({...defaultMockReturn});
});

afterEach(() => {
    resetAll();
    vi.clearAllMocks();
});

describe('KnowledgeBaseListItem', () => {
    it('renders knowledge base name', () => {
        render(
            <KnowledgeBaseListItem
                knowledgeBase={mockKnowledgeBase}
                remainingTags={mockRemainingTags}
                tags={mockTags}
            />
        );

        expect(screen.getByText('Test KB')).toBeInTheDocument();
    });

    it('underlines the name when the row is hovered to signal it opens the details page', () => {
        render(
            <KnowledgeBaseListItem
                knowledgeBase={mockKnowledgeBase}
                remainingTags={mockRemainingTags}
                tags={mockTags}
            />
        );

        expect(screen.getByText('Test KB')).toHaveClass('group-hover/row:underline');
    });

    it('renders max chunk size', () => {
        render(
            <KnowledgeBaseListItem
                knowledgeBase={mockKnowledgeBase}
                remainingTags={mockRemainingTags}
                tags={mockTags}
            />
        );

        expect(screen.getByText('Max chunk: 1024')).toBeInTheDocument();
    });

    it('renders overlap', () => {
        render(
            <KnowledgeBaseListItem
                knowledgeBase={mockKnowledgeBase}
                remainingTags={mockRemainingTags}
                tags={mockTags}
            />
        );

        expect(screen.getByText('Overlap: 200')).toBeInTheDocument();
    });

    it('renders tag list', () => {
        render(
            <KnowledgeBaseListItem
                knowledgeBase={mockKnowledgeBase}
                remainingTags={mockRemainingTags}
                tags={mockTags}
            />
        );

        expect(screen.getByTestId('tag-list-kb-1')).toBeInTheDocument();
    });

    it('renders last modified date', () => {
        render(
            <KnowledgeBaseListItem
                knowledgeBase={mockKnowledgeBase}
                remainingTags={mockRemainingTags}
                tags={mockTags}
            />
        );

        expect(screen.getAllByText(/Modified/)[0]).toBeInTheDocument();
    });

    it('shows Never modified when no lastModifiedDate', () => {
        const kbWithoutDate = {...mockKnowledgeBase, lastModifiedDate: undefined};

        render(
            <KnowledgeBaseListItem knowledgeBase={kbWithoutDate} remainingTags={mockRemainingTags} tags={mockTags} />
        );

        expect(screen.getByText('Never modified')).toBeInTheDocument();
    });

    it('renders dropdown menu', () => {
        render(
            <KnowledgeBaseListItem
                knowledgeBase={mockKnowledgeBase}
                remainingTags={mockRemainingTags}
                tags={mockTags}
            />
        );

        expect(screen.getByTestId('dropdown-menu')).toBeInTheDocument();
    });

    it('calls handleEditClick when Edit is clicked', async () => {
        render(
            <KnowledgeBaseListItem
                knowledgeBase={mockKnowledgeBase}
                remainingTags={mockRemainingTags}
                tags={mockTags}
            />
        );

        await userEvent.click(screen.getByRole('button', {name: 'Edit'}));

        expect(hoisted.handleEditClick).toHaveBeenCalled();
    });

    it('calls handleShowDeleteDialog without opening the knowledge base when Delete is clicked', async () => {
        render(
            <KnowledgeBaseListItem
                knowledgeBase={mockKnowledgeBase}
                remainingTags={mockRemainingTags}
                tags={mockTags}
            />
        );

        await userEvent.click(screen.getByRole('button', {name: 'Delete'}));

        expect(hoisted.handleShowDeleteDialog).toHaveBeenCalled();
        expect(hoisted.handleKnowledgeBaseClick).not.toHaveBeenCalled();
    });

    it('hides Edit without KNOWLEDGE_BASE_EDIT', () => {
        hoistedScope.grantedScopes = ['KNOWLEDGE_BASE_DELETE'];

        render(
            <KnowledgeBaseListItem
                knowledgeBase={mockKnowledgeBase}
                remainingTags={mockRemainingTags}
                tags={mockTags}
            />
        );

        expect(screen.queryByText('Edit')).not.toBeInTheDocument();
        expect(screen.getByText('Delete')).toBeInTheDocument();
    });

    it('hides the dropdown menu without edit or delete scope', () => {
        hoistedScope.grantedScopes = [];

        render(
            <KnowledgeBaseListItem
                knowledgeBase={mockKnowledgeBase}
                remainingTags={mockRemainingTags}
                tags={mockTags}
            />
        );

        expect(screen.queryByTestId('dropdown-menu')).not.toBeInTheDocument();
    });

    it('calls handleKnowledgeBaseClick when item is clicked', async () => {
        render(
            <KnowledgeBaseListItem
                knowledgeBase={mockKnowledgeBase}
                remainingTags={mockRemainingTags}
                tags={mockTags}
            />
        );

        const itemContainer = screen.getByText('Test KB').closest('[class*="cursor-pointer"]');
        await userEvent.click(itemContainer!);

        expect(hoisted.handleKnowledgeBaseClick).toHaveBeenCalled();
    });

    it('shows edit dialog when showEditDialog is true', () => {
        hoisted.mockUseKnowledgeBaseListItem.mockReturnValue({
            ...defaultMockReturn,
            showEditDialog: true,
        });

        render(
            <KnowledgeBaseListItem
                knowledgeBase={mockKnowledgeBase}
                remainingTags={mockRemainingTags}
                tags={mockTags}
            />
        );

        expect(screen.getByTestId('edit-dialog')).toBeInTheDocument();
    });

    it('shows delete dialog when showDeleteDialog is true', () => {
        hoisted.mockUseKnowledgeBaseListItem.mockReturnValue({
            ...defaultMockReturn,
            showDeleteDialog: true,
        });

        render(
            <KnowledgeBaseListItem
                knowledgeBase={mockKnowledgeBase}
                remainingTags={mockRemainingTags}
                tags={mockTags}
            />
        );

        expect(screen.getByTestId('delete-dialog')).toBeInTheDocument();
    });

    it('shows Promote to environment when there are two or more environments', () => {
        render(
            <KnowledgeBaseListItem
                knowledgeBase={mockKnowledgeBase}
                remainingTags={mockRemainingTags}
                tags={mockTags}
            />
        );

        expect(screen.getByRole('button', {name: /^Promote to environment/})).toBeInTheDocument();
    });

    it('hides Promote to environment when there is only one environment', () => {
        hoisted.environmentsResult = {data: {environments: [{id: '0', name: 'Development'}]}};

        render(
            <KnowledgeBaseListItem
                knowledgeBase={mockKnowledgeBase}
                remainingTags={mockRemainingTags}
                tags={mockTags}
            />
        );

        expect(screen.queryByRole('button', {name: /^Promote to environment/})).not.toBeInTheDocument();
    });

    it('shows Promote to environment as an Enterprise Edition feature outside the enterprise edition', () => {
        hoisted.edition = 'CE';

        render(
            <KnowledgeBaseListItem
                knowledgeBase={mockKnowledgeBase}
                remainingTags={mockRemainingTags}
                tags={mockTags}
            />
        );

        const promoteMenuItem = screen.getByRole('button', {name: /^Promote to environment/});

        expect(promoteMenuItem).toHaveTextContent('EE');
    });

    it('opens the promotion dialog for the knowledge base without opening the knowledge base', async () => {
        render(
            <KnowledgeBaseListItem
                knowledgeBase={mockKnowledgeBase}
                remainingTags={mockRemainingTags}
                tags={mockTags}
            />
        );

        expect(screen.queryByTestId('environment-promotion-dialog')).not.toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: /^Promote to environment/}));

        expect(await screen.findByTestId('environment-promotion-dialog')).toBeInTheDocument();
        expect(hoisted.handleKnowledgeBaseClick).not.toHaveBeenCalled();
        expect(hoisted.promotionDialogProps[0]).toMatchObject({
            resourceType: 'KNOWLEDGE_BASE',
            sourceEnvironmentId: 0,
            sourceId: 'kb-1',
            sourceName: 'Test KB',
            targetListPath: '/automation/knowledge-bases',
        });
    });

    it('passes correct props to hook', () => {
        render(
            <KnowledgeBaseListItem
                knowledgeBase={mockKnowledgeBase}
                remainingTags={mockRemainingTags}
                tags={mockTags}
            />
        );

        expect(hoisted.mockUseKnowledgeBaseListItem).toHaveBeenCalledWith({
            knowledgeBase: mockKnowledgeBase,
        });
    });
});
