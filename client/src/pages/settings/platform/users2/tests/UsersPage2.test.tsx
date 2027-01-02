import {EditionType, applicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {render, screen, userEvent, waitFor, windowResizeObserver, within} from '@/shared/util/test-utils';
import {MemoryRouter} from 'react-router-dom';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import UsersPage2 from '../UsersPage2';

const hoisted = vi.hoisted(() => ({
    handleActivate: vi.fn(),
    handleDeactivateOpen: vi.fn(),
    handleDeleteOpen: vi.fn(),
    handleEditOpen: vi.fn(),
    handleInviteOpen: vi.fn(),
    usersTableState: {
        error: null as unknown,
        isLoading: false,
        pageNumber: 0,
        pageSize: 20,
        totalElements: 0,
        totalPages: 1,
        users: [] as unknown[],
    },
}));

vi.mock('@/pages/settings/platform/users/components/hooks/useUsersTable', () => ({
    default: () => hoisted.usersTableState,
}));

vi.mock('@/pages/settings/platform/users/components/hooks/useActivateUser', () => ({
    default: () => ({handleActivate: hoisted.handleActivate, isPending: false}),
}));

vi.mock('@/pages/settings/platform/users/components/hooks/useDeactivateUserAlertDialog', () => ({
    default: () => ({handleOpen: hoisted.handleDeactivateOpen}),
}));

vi.mock('@/pages/settings/platform/users/components/hooks/useDeleteUserAlertDialog', () => ({
    default: () => ({handleClose: vi.fn(), handleDelete: vi.fn(), handleOpen: hoisted.handleDeleteOpen, open: false}),
}));

vi.mock('@/pages/settings/platform/users/components/hooks/useEditUserDialog', () => ({
    default: () => ({handleOpen: hoisted.handleEditOpen}),
}));

vi.mock('@/pages/settings/platform/users/components/hooks/useInviteUserDialog', () => ({
    default: () => ({handleOpen: hoisted.handleInviteOpen}),
}));

vi.mock('@/pages/settings/platform/users/components/DeactivateUserAlertDialog', () => ({default: () => null}));

vi.mock('@/pages/settings/platform/users/components/DeleteUserAlertDialog', () => ({default: () => null}));

vi.mock('@/pages/settings/platform/users/components/EditUserDialog', () => ({default: () => null}));

vi.mock('@/pages/settings/platform/users/components/InviteUserDialog', () => ({default: () => null}));

const USERS = [
    {
        activated: true,
        authorities: ['ROLE_USER'],
        email: 'zoe@test.com',
        externalId: 'idp-zoe',
        firstName: 'Zoe',
        id: '1',
        lastName: 'Adams',
        login: 'zoe',
    },
    {
        activated: false,
        activationPending: true,
        authorities: ['ROLE_ADMIN'],
        email: 'adam@test.com',
        externalId: null,
        firstName: 'Adam',
        id: '2',
        lastName: 'Young',
        login: 'adam',
    },
];

const renderPage = () =>
    render(
        <MemoryRouter>
            <UsersPage2 />
        </MemoryRouter>
    );

const getUserNames = () =>
    within(screen.getByRole('list', {name: 'Users'}))
        .getAllByRole('listitem')
        .map((listItem) => listItem.querySelector('button, span')?.textContent);

describe('UsersPage2', () => {
    beforeEach(() => {
        windowResizeObserver();

        hoisted.usersTableState = {
            error: null,
            isLoading: false,
            pageNumber: 0,
            pageSize: 20,
            totalElements: USERS.length,
            totalPages: 1,
            users: USERS,
        };

        applicationInfoStore.setState((state) => ({...state, application: {edition: EditionType.EE}}));
    });

    afterEach(() => {
        vi.clearAllMocks();
    });

    it('shows the first-run card with a docs link when there are no users', () => {
        hoisted.usersTableState = {...hoisted.usersTableState, totalElements: 0, users: []};

        renderPage();

        expect(screen.getByText('No Users')).toBeInTheDocument();
        expect(screen.getByRole('link', {name: /How users work/})).toHaveAttribute(
            'href',
            'https://docs.bytechef.io/platform/settings/users'
        );
    });

    it('lists the users sorted by name with their role, status and a count in the title', () => {
        renderPage();

        expect(screen.getByLabelText('2 users')).toBeInTheDocument();
        expect(getUserNames()).toEqual(['Adam Young', 'Zoe Adams']);
        expect(screen.getByText('zoe@test.com')).toBeInTheDocument();
        expect(screen.getByText('idp-zoe')).toBeInTheDocument();
        expect(screen.getByText('Admin')).toBeInTheDocument();
        expect(screen.getByText('Active')).toBeInTheDocument();
        expect(screen.getByText('Pending')).toBeInTheDocument();
    });

    it('pages through the users from the footer below the list', async () => {
        hoisted.usersTableState = {...hoisted.usersTableState, totalElements: 60, totalPages: 3};

        renderPage();

        const listFooter = screen.getByTestId('list-footer');

        const pagination = within(listFooter).getByRole('navigation', {name: 'Users pages'});

        expect(within(pagination).getByText('Showing 1 to 20 of 60 results')).toBeInTheDocument();

        await userEvent.click(within(pagination).getByRole('button', {name: 'Next'}));

        expect(within(pagination).getByText('Showing 21 to 40 of 60 results')).toBeInTheDocument();
        expect(within(pagination).getByText('Page 2 of 3')).toBeInTheDocument();
    });

    it('hides the footer when all users fit on one page', () => {
        renderPage();

        expect(screen.queryByTestId('list-footer')).not.toBeInTheDocument();
    });

    it('filters the users by name, email or external id', async () => {
        renderPage();

        await userEvent.type(screen.getByRole('searchbox', {name: 'Search users'}), 'idp-zoe');

        expect(getUserNames()).toEqual(['Zoe Adams']);
    });

    it('sorts the users by the email column', async () => {
        renderPage();

        await userEvent.click(screen.getByRole('button', {name: /^Email:/}));

        expect(getUserNames()).toEqual(['Adam Young', 'Zoe Adams']);

        await userEvent.click(screen.getByRole('button', {name: /^Email:/}));

        expect(getUserNames()).toEqual(['Zoe Adams', 'Adam Young']);
    });

    it('opens the delete dialog from the row menu', async () => {
        renderPage();

        await userEvent.click(screen.getByRole('button', {name: 'More actions for Zoe Adams'}));

        await userEvent.click(await screen.findByRole('menuitem', {name: 'Delete'}));

        await waitFor(() => expect(hoisted.handleDeleteOpen).toHaveBeenCalledWith('zoe'));
    });

    it('opens the deactivate dialog from the menu of an active user', async () => {
        renderPage();

        await userEvent.click(screen.getByRole('button', {name: 'More actions for Zoe Adams'}));

        await userEvent.click(await screen.findByRole('menuitem', {name: 'Deactivate'}));

        await waitFor(() => expect(hoisted.handleDeactivateOpen).toHaveBeenCalledWith('zoe'));
    });

    it('activates a deactivated user from the row menu', async () => {
        hoisted.usersTableState = {
            ...hoisted.usersTableState,
            users: [USERS[0], {...USERS[1], activationPending: false}],
        };

        renderPage();

        expect(screen.getByText('Deactivated')).toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: 'More actions for Adam Young'}));

        await userEvent.click(await screen.findByRole('menuitem', {name: 'Activate'}));

        await waitFor(() => expect(hoisted.handleActivate).toHaveBeenCalledWith('adam'));
    });

    it('offers neither activation nor deactivation for a pending user', async () => {
        renderPage();

        await userEvent.click(screen.getByRole('button', {name: 'More actions for Adam Young'}));

        expect(await screen.findByRole('menuitem', {name: 'Delete'})).toBeInTheDocument();
        expect(screen.queryByRole('menuitem', {name: 'Activate'})).not.toBeInTheDocument();
        expect(screen.queryByRole('menuitem', {name: 'Deactivate'})).not.toBeInTheDocument();
    });

    it('opens the edit dialog when the user name is clicked', async () => {
        renderPage();

        await userEvent.click(screen.getByRole('button', {name: 'Zoe Adams'}));

        expect(hoisted.handleEditOpen).toHaveBeenCalledWith('zoe');
    });

    it('offers no role editing in the Community edition', async () => {
        applicationInfoStore.setState((state) => ({...state, application: {edition: EditionType.CE}}));

        renderPage();

        expect(screen.queryByRole('button', {name: 'Zoe Adams'})).not.toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: 'More actions for Zoe Adams'}));

        expect(await screen.findByRole('menuitem', {name: 'Delete'})).toBeInTheDocument();
        expect(screen.queryByRole('menuitem', {name: 'Edit Role'})).not.toBeInTheDocument();
    });

    it('opens the invite dialog', async () => {
        renderPage();

        await userEvent.click(screen.getByRole('button', {name: 'Invite User'}));

        expect(hoisted.handleInviteOpen).toHaveBeenCalled();
    });

    it('shows a skeleton while loading', () => {
        hoisted.usersTableState = {...hoisted.usersTableState, isLoading: true, users: []};

        renderPage();

        expect(screen.getByLabelText('Loading users')).toBeInTheDocument();
        expect(screen.queryByText('zoe@test.com')).not.toBeInTheDocument();
    });

    it('shows the error message when the users cannot be loaded', () => {
        hoisted.usersTableState = {...hoisted.usersTableState, error: new Error('Boom')};

        renderPage();

        expect(screen.getByText('Failed to load users: Boom')).toBeInTheDocument();
    });
});
