import {render, screen, userEvent, windowResizeObserver} from '@/shared/util/test-utils';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import ApprovalTaskCreateDialog from '../ApprovalTaskCreateDialog';

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/middleware/graphql')>()),
    useCreateApprovalTaskMutation: () => ({mutate: vi.fn()}),
    useUsersQuery: () => ({data: undefined}),
}));

beforeEach(() => {
    windowResizeObserver();
    vi.useFakeTimers({now: new Date('2026-12-15T12:00:00Z'), toFake: ['Date']});
});

afterEach(() => {
    vi.useRealTimers();
    vi.unstubAllEnvs();
});

describe('ApprovalTaskCreateDialog due date', () => {
    it.each(['Europe/Zagreb', 'America/Los_Angeles'])('should keep the picked day in %s', async (timeZone) => {
        vi.stubEnv('TZ', timeZone);

        render(<ApprovalTaskCreateDialog />);

        await userEvent.click(screen.getByRole('button', {name: 'New Approval Task'}));
        await userEvent.click(screen.getByRole('button', {name: 'Pick a date'}));
        await userEvent.click(screen.getByLabelText('Friday, December 25th, 2026'));

        expect(screen.getByText('December 25th, 2026')).toBeInTheDocument();
    });
});
