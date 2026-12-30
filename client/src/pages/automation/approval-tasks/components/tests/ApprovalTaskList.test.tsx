import {AUTHORITIES} from '@/shared/constants';
import {authenticationStore} from '@/shared/stores/useAuthenticationStore';
import {render, screen, userEvent} from '@/shared/util/test-utils';
import {MemoryRouter} from 'react-router-dom';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import ApprovalTaskList from '../ApprovalTaskList';

import type {UserI} from '@/shared/models/user.model';

import type {ApprovalTaskI} from '../../types/types';

const {approvalTasksRef, handleStatusToggleMock, navigateMock} = vi.hoisted(() => ({
    approvalTasksRef: {current: [] as Partial<ApprovalTaskI>[]},
    handleStatusToggleMock: vi.fn(),
    navigateMock: vi.fn(),
}));

vi.mock('react-router-dom', async (importOriginal) => ({
    ...(await importOriginal<typeof import('react-router-dom')>()),
    useNavigate: () => navigateMock,
}));

vi.mock('../../stores/useApprovalTasksStore', () => {
    const state = {
        getFormattedDueDate: () => '',
        getHighlightedAssignee: () => 'Ana Test',
        getHighlightedDescription: () => '',
        getHighlightedTitle: () => 'Send the report?',
        getPriorityColor: () => '',
        getStatusIcon: () => <span>Status icon</span>,
        hasActiveFilters: () => false,
        searchQuery: '',
        selectedApprovalTaskId: null,
    };

    return {
        useApprovalTasksStore: (selector?: (currentState: typeof state) => unknown) =>
            selector ? selector(state) : state,
    };
});

vi.mock('../hooks/useApprovalTaskList', () => ({
    useApprovalTaskList: () => ({
        emptyStateMessage: 'No approval tasks yet',
        filteredApprovalTasks: approvalTasksRef.current,
        handleClearFilters: vi.fn(),
        handleSelectApprovalTask: vi.fn(),
        handleSortChange: vi.fn(),
        handleStatusToggle: handleStatusToggleMock,
        sortBy: 'created',
        sortDirection: 'desc',
        totalApprovalTaskCount: 0,
    }),
}));

vi.mock('../ApprovalTaskActiveFilterBadges', () => ({default: () => null}));
vi.mock('../ApprovalTaskFilters', () => ({default: () => null}));
vi.mock('../ApprovalTaskSearch', () => ({default: () => null}));
vi.mock('../ApprovalTaskSortMenu', () => ({default: () => null}));

const signIn = (authority: string) =>
    authenticationStore.setState({
        account: {authorities: [authority]} as unknown as UserI,
        authenticated: true,
    });

const renderList = () =>
    render(
        <MemoryRouter>
            <ApprovalTaskList />
        </MemoryRouter>
    );

describe('ApprovalTaskList', () => {
    beforeEach(() => {
        vi.clearAllMocks();

        approvalTasksRef.current = [];
    });

    afterEach(() => {
        authenticationStore.setState({account: undefined, authenticated: false});
    });

    it('navigates back to automation from the header back button', async () => {
        const user = userEvent.setup();

        renderList();

        await user.click(screen.getByRole('button', {name: 'Back'}));

        expect(navigateMock).toHaveBeenCalledWith('/automation');
    });

    describe('with a task', () => {
        beforeEach(() => {
            approvalTasksRef.current = [
                {attachments: [], comments: [], dependencies: [], id: '5', priority: 'medium', status: 'open'},
            ];
        });

        it('shows the status of a card without a button to its assignee', async () => {
            signIn(AUTHORITIES.USER);

            const user = userEvent.setup();

            renderList();

            expect(screen.queryByTitle(/Click to change status/)).not.toBeInTheDocument();
            expect(screen.getByTitle('Status: open')).not.toHaveAttribute('role');

            await user.click(screen.getByText('Status icon'));

            expect(handleStatusToggleMock).not.toHaveBeenCalled();
        });

        it('lets an administrator change the status on a card', async () => {
            signIn(AUTHORITIES.ADMIN);

            const user = userEvent.setup();

            renderList();

            await user.click(screen.getByTitle(/Click to change status/));

            expect(handleStatusToggleMock).toHaveBeenCalled();
        });
    });
});
