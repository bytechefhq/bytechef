import {render, screen} from '@/shared/util/test-utils';
import userEvent from '@testing-library/user-event';
import {beforeAll, describe, expect, it, vi} from 'vitest';

import EnvironmentPromotionConnectionRow from '../EnvironmentPromotionConnectionRow';

beforeAll(() => {
    Element.prototype.hasPointerCapture = vi.fn(() => false);
    Element.prototype.setPointerCapture = vi.fn();
    Element.prototype.releasePointerCapture = vi.fn();
});

const CONNECTION = {
    componentName: 'slack',
    connectionVersion: 1,
    existingTargetConnectionIds: [],
    sourceConnectionId: 'conn-1',
    sourceConnectionName: 'Slack Prod',
    suggestedTargetConnectionId: '9',
    targetCandidates: [
        {connectionId: '9', name: 'Slack Staging'},
        {connectionId: '10', name: 'Slack Staging (2)'},
    ],
    usedBy: [],
};

describe('EnvironmentPromotionConnectionRow', () => {
    it('lists exactly the target candidates and preselects the suggested one', async () => {
        const user = userEvent.setup();

        render(
            <EnvironmentPromotionConnectionRow
                connection={CONNECTION}
                onTargetConnectionIdChange={vi.fn()}
                targetConnectionId="9"
            />
        );

        expect(screen.getByText('Slack Staging')).toBeInTheDocument();

        await user.click(screen.getByLabelText('Target connection for Slack Prod'));

        expect(await screen.findAllByRole('option')).toHaveLength(2);
        expect(screen.getByRole('option', {name: 'Slack Staging (2)'})).toBeInTheDocument();
    });

    it('offers Unresolved only when there is no suggested target', async () => {
        const user = userEvent.setup();

        render(
            <EnvironmentPromotionConnectionRow
                connection={{...CONNECTION, suggestedTargetConnectionId: null}}
                onTargetConnectionIdChange={vi.fn()}
                targetConnectionId={undefined}
            />
        );

        await user.click(screen.getByLabelText('Target connection for Slack Prod'));

        expect(await screen.findByRole('option', {name: 'Unresolved'})).toBeInTheDocument();
        expect(screen.getAllByRole('option')).toHaveLength(3);
    });

    it('offers to keep the current connections only when the steps use more than one', async () => {
        const user = userEvent.setup();

        render(
            <EnvironmentPromotionConnectionRow
                connection={{
                    ...CONNECTION,
                    existingTargetConnectionIds: ['9', '10'],
                    suggestedTargetConnectionId: null,
                }}
                onTargetConnectionIdChange={vi.fn()}
                targetConnectionId="KEEP_EXISTING"
            />
        );

        expect(screen.getByText('Keep current connections (2)')).toBeInTheDocument();

        await user.click(screen.getByLabelText('Target connection for Slack Prod'));

        expect(await screen.findAllByRole('option')).toHaveLength(3);
        expect(screen.queryByRole('option', {name: 'Unresolved'})).not.toBeInTheDocument();
    });

    it('offers only the candidates when the steps use exactly one connection', async () => {
        const user = userEvent.setup();

        render(
            <EnvironmentPromotionConnectionRow
                connection={{...CONNECTION, existingTargetConnectionIds: ['9']}}
                onTargetConnectionIdChange={vi.fn()}
                targetConnectionId="9"
            />
        );

        await user.click(screen.getByLabelText('Target connection for Slack Prod'));

        expect(await screen.findAllByRole('option')).toHaveLength(2);
        expect(screen.queryByRole('option', {name: /Keep current connections/})).not.toBeInTheDocument();
    });

    it('wraps a long used-by name instead of pushing the connection picker out of the row', () => {
        const longUsedByName = 'workflow_b3e57a54-fb83-4567-92d1-0a7548388546 › slack_1';

        render(
            <EnvironmentPromotionConnectionRow
                connection={{...CONNECTION, usedBy: [longUsedByName]}}
                onTargetConnectionIdChange={vi.fn()}
                targetConnectionId="9"
            />
        );

        const usedByBadge = screen.getByText(longUsedByName);

        expect(usedByBadge).toHaveClass('max-w-full', 'whitespace-normal', 'break-all');
        expect(usedByBadge.closest('.flex-col')).toHaveClass('min-w-0', 'flex-1');
        expect(screen.getByLabelText('Target connection for Slack Prod')).toHaveClass('shrink-0');
    });
});
