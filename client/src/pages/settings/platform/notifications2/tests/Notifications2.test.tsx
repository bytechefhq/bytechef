import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {Notification} from '@/shared/middleware/platform/notification';
import {render, screen, userEvent, within} from '@/shared/util/test-utils';
import {MemoryRouter} from 'react-router-dom';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import Notifications2 from '../Notifications2';

const hoisted = vi.hoisted(() => ({
    isNotificationsLoading: false,
    notificationsData: [] as Notification[],
    openDeleteDialog: vi.fn(),
    openEditDialog: vi.fn(),
}));

vi.mock('@/pages/settings/platform/notifications/hooks/useNotifications', () => ({
    default: () => ({
        closeDeleteDialog: vi.fn(),
        closeEditDialog: vi.fn(),
        closeSigningSecretDialog: vi.fn(),
        form: {},
        handleDeleteNotification: vi.fn(),
        isDeleteDialogOpen: false,
        isEditDialogOpen: false,
        isNotificationsLoading: hoisted.isNotificationsLoading,
        notificationsData: hoisted.notificationsData,
        notificationsError: null,
        openDeleteDialog: hoisted.openDeleteDialog,
        openEditDialog: hoisted.openEditDialog,
        regenerateSigningSecret: vi.fn(),
        saveNotification: vi.fn(),
        selectedNotification: undefined,
        signingSecret: undefined,
        testNotification: vi.fn(),
    }),
}));

const createNotification = (
    id: number,
    name: string,
    lastModifiedDate: string,
    eventTypes: Array<'JOB_COMPLETED' | 'JOB_CREATED' | 'JOB_FAILED' | 'JOB_STARTED'>
): Notification => ({
    id,
    lastModifiedBy: 'admin@localhost.com',
    lastModifiedDate: new Date(lastModifiedDate),
    name,
    notificationEvents: eventTypes.map((type, index) => ({id: index + 1, type})),
    settings: {},
    type: 'SLACK',
});

const renderNotifications = () =>
    render(
        <TooltipProvider>
            <MemoryRouter>
                <Notifications2 />
            </MemoryRouter>
        </TooltipProvider>
    );

const getRowNames = () =>
    within(screen.getByRole('list', {name: 'Notifications'}))
        .getAllByRole('listitem')
        .map((row) => within(row).getAllByRole('button')[0].textContent);

describe('Notifications2', () => {
    beforeEach(() => {
        hoisted.isNotificationsLoading = false;
        hoisted.notificationsData = [];

        vi.clearAllMocks();
    });

    it('shows only the empty state button when there are no notifications', () => {
        renderNotifications();

        expect(screen.getByText('No Notifications')).toBeInTheDocument();
        expect(screen.getAllByRole('button', {name: 'New Notification'})).toHaveLength(1);
    });

    it('shows skeletons while notifications load', () => {
        hoisted.isNotificationsLoading = true;

        renderNotifications();

        expect(screen.getByTestId('list-header-skeleton')).toBeInTheDocument();
        expect(screen.getByLabelText('Loading notifications')).toBeInTheDocument();
    });

    it('lists notifications with a count, compact events and the header button', () => {
        hoisted.notificationsData = [
            createNotification(1, 'Datadog', '2026-02-01T10:00:00Z', [
                'JOB_COMPLETED',
                'JOB_FAILED',
                'JOB_STARTED',
                'JOB_CREATED',
            ]),
        ];

        renderNotifications();

        expect(screen.getByLabelText('1 notification')).toBeInTheDocument();
        expect(screen.getAllByRole('button', {name: 'New Notification'})).toHaveLength(1);
        expect(screen.getByText('JOB_COMPLETED')).toBeInTheDocument();
        expect(screen.getByText('JOB_FAILED')).toBeInTheDocument();
        expect(screen.queryByText('JOB_STARTED')).not.toBeInTheDocument();
        expect(screen.getByText('+2')).toBeInTheDocument();
        expect(screen.getByText('Slack')).toBeInTheDocument();
        expect(screen.getByText('Feb 1, 2026')).toBeInTheDocument();
        expect(screen.queryByText('No Notifications')).not.toBeInTheDocument();
    });

    it('opens the edit dialog from a row click and edit or delete from the row menu', async () => {
        const notification = createNotification(1, 'Datadog', '2026-02-01T10:00:00Z', ['JOB_FAILED']);

        hoisted.notificationsData = [notification];

        renderNotifications();

        await userEvent.click(screen.getByText('JOB_FAILED'));

        expect(hoisted.openEditDialog).toHaveBeenCalledWith(notification);

        await userEvent.click(screen.getByRole('button', {name: 'More actions for Datadog'}));
        await userEvent.click(screen.getByRole('menuitem', {name: 'Delete'}));

        expect(hoisted.openDeleteDialog).toHaveBeenCalledWith(notification);
        expect(hoisted.openEditDialog).toHaveBeenCalledTimes(1);
    });

    it('sorts by modified date and searches by name', async () => {
        hoisted.notificationsData = [
            createNotification(1, 'Datadog', '2026-01-01T10:00:00Z', ['JOB_FAILED']),
            createNotification(2, 'Alerts', '2026-03-01T10:00:00Z', ['JOB_COMPLETED']),
        ];

        renderNotifications();

        expect(getRowNames()).toEqual(['Alerts', 'Datadog']);

        await userEvent.click(screen.getByRole('button', {name: /^modified: sort/i}));

        expect(getRowNames()).toEqual(['Alerts', 'Datadog']);

        await userEvent.click(screen.getByRole('button', {name: /^modified: sort/i}));

        expect(getRowNames()).toEqual(['Datadog', 'Alerts']);

        await userEvent.type(screen.getByRole('searchbox', {name: 'Search notifications'}), 'data');

        expect(getRowNames()).toEqual(['Datadog']);
    });

    it('renders the TanStack column header with sort buttons and plain labels in their grid areas', () => {
        hoisted.notificationsData = [createNotification(1, 'Datadog', '2026-02-01T10:00:00Z', ['JOB_FAILED'])];

        renderNotifications();

        const nameSortButton = screen.getByRole('button', {name: /^name: sort/i});
        const modifiedSortButton = screen.getByRole('button', {name: /^modified: sort/i});

        expect(nameSortButton).toHaveAttribute('aria-pressed', 'true');
        expect(nameSortButton.parentElement).toHaveClass('[grid-area:name]', 'flex', 'items-center');
        expect(modifiedSortButton).toHaveAttribute('aria-pressed', 'false');
        expect(modifiedSortButton.parentElement).toHaveClass('[grid-area:date]');
        expect(screen.getByText('Events')).toHaveClass('[grid-area:events]', 'uppercase');
        expect(screen.getByText('Modified by')).toHaveClass('[grid-area:author]', 'uppercase');
    });

    it('renders TanStack row cells in their grid areas with fallbacks for missing values', async () => {
        const notification: Notification = {
            ...createNotification(1, 'Datadog', '2026-02-01T10:00:00Z', []),
            lastModifiedBy: undefined,
            lastModifiedDate: undefined,
            type: 'WEBHOOK',
        };

        hoisted.notificationsData = [notification];

        renderNotifications();

        const row = within(screen.getByRole('list', {name: 'Notifications'})).getByRole('listitem');
        const nameButton = within(row).getByRole('button', {name: 'Datadog'});

        expect(nameButton.parentElement).toHaveClass('[grid-area:name]', 'flex-col');
        expect(within(row).getByText('Webhook')).toBeInTheDocument();
        expect(within(row).getAllByText('-')).toHaveLength(2);
        expect(row.querySelector('.\\[grid-area\\:menu\\]')).toHaveAttribute('data-interactive', '');

        await userEvent.click(nameButton);

        expect(hoisted.openEditDialog).toHaveBeenCalledTimes(1);
        expect(hoisted.openEditDialog).toHaveBeenCalledWith(notification);
    });

    it('opens the edit dialog from the row menu', async () => {
        const notification = createNotification(1, 'Datadog', '2026-02-01T10:00:00Z', ['JOB_FAILED']);

        hoisted.notificationsData = [notification];

        renderNotifications();

        await userEvent.click(screen.getByRole('button', {name: 'More actions for Datadog'}));
        await userEvent.click(screen.getByRole('menuitem', {name: 'Edit'}));

        expect(hoisted.openEditDialog).toHaveBeenCalledTimes(1);
        expect(hoisted.openEditDialog).toHaveBeenCalledWith(notification);
    });
});
