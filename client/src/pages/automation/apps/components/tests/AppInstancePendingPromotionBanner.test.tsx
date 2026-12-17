import {render, screen, stubMutation, userEvent} from '@/shared/util/test-utils';
import {QueryClient} from '@tanstack/react-query';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import AppInstancePendingPromotionBanner from '../AppInstancePendingPromotionBanner';

const hoisted = vi.hoisted(() => ({
    useAppInstancePromotionSourceQueryMock: vi.fn(),
}));

vi.mock('@/shared/middleware/graphql', async () => ({
    ...(await vi.importActual<Record<string, unknown>>('@/shared/middleware/graphql')),
    useAppInstancePromotionSourceQuery: hoisted.useAppInstancePromotionSourceQueryMock,
    useDismissAppInstancePromotionMutation: vi.fn(),
    useDropAppInstancePendingPromotionMutation: vi.fn(),
}));

const {useDismissAppInstancePromotionMutation, useDropAppInstancePendingPromotionMutation} =
    await import('@/shared/middleware/graphql');

const dismissMutation = stubMutation(vi.mocked(useDismissAppInstancePromotionMutation));
const dropMutation = stubMutation(vi.mocked(useDropAppInstancePendingPromotionMutation));

const mockPendingPromotion = (pendingPromotion: Record<string, unknown> | null) => {
    hoisted.useAppInstancePromotionSourceQueryMock.mockReturnValue({
        data: {
            appInstance: {
                currentDeployment: null,
                id: '21',
                latestCompletedPromotion: null,
                linkedInstances: [],
                pendingPromotion: pendingPromotion && {
                    ciDeployRequired: false,
                    createdDate: '2026-12-02T10:00:00Z',
                    deployment: {id: '9', status: 'BUILDING'},
                    id: '5',
                    narrowings: 1,
                    reason: null,
                    retargets: 2,
                    reverted: 0,
                    skipped: 0,
                    status: 'DEPLOYING',
                    version: {id: '3', name: 'v3'},
                    warnings: [],
                    widenings: 4,
                    ...pendingPromotion,
                },
            },
        },
        isLoading: false,
    });
};

describe('AppInstancePendingPromotionBanner', () => {
    beforeEach(() => {
        vi.clearAllMocks();

        mockPendingPromotion(null);
    });

    afterEach(() => {
        vi.restoreAllMocks();
    });

    it('renders nothing without a pending promotion', () => {
        const {container} = render(<AppInstancePendingPromotionBanner appInstanceId="21" canManage={true} />);

        expect(container).toBeEmptyDOMElement();
        expect(hoisted.useAppInstancePromotionSourceQueryMock).toHaveBeenCalledWith({appInstanceId: '21'});
    });

    it('shows an open promotion with its deployment status and the pending changes', () => {
        mockPendingPromotion({});

        render(<AppInstancePendingPromotionBanner appInstanceId="21" canManage={true} />);

        expect(screen.getByText('Promoting version v3: Building. 3 changes wait for the deployment.')).toBeVisible();
        expect(screen.getByText('A deployment is in progress.')).toBeVisible();
        expect(screen.queryByRole('button', {name: 'Drop pending changes'})).not.toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Dismiss'})).not.toBeInTheDocument();
    });

    it('shows the CI instruction for a promotion that only waits for the bindings', () => {
        mockPendingPromotion({ciDeployRequired: true, deployment: null, status: 'BINDINGS_ONLY'});

        render(<AppInstancePendingPromotionBanner appInstanceId="21" canManage={true} />);

        expect(screen.getByText('Deploy version v3 through CI to finish this promotion.')).toBeVisible();
        expect(screen.getByRole('button', {name: 'Drop pending changes'})).toBeVisible();
        expect(screen.queryByText('A deployment is in progress.')).not.toBeInTheDocument();
    });

    it('shows a failed promotion with its reason and the skipped changes', () => {
        mockPendingPromotion({deployment: null, reason: 'Build failed', skipped: 2, status: 'FAILED'});

        render(<AppInstancePendingPromotionBanner appInstanceId="21" canManage={true} />);

        expect(screen.getByText('Promotion of version v3 failed: Build failed. 2 changes were skipped.')).toBeVisible();
        expect(screen.getByRole('button', {name: 'Dismiss'})).toBeVisible();
        expect(screen.queryByRole('button', {name: 'Drop pending changes'})).not.toBeInTheDocument();
        expect(screen.queryByText('A deployment is in progress.')).not.toBeInTheDocument();
    });

    it('does not add skipped to widenings on a failed row', () => {
        mockPendingPromotion({narrowings: 1, retargets: 1, skipped: 2, status: 'FAILED', widenings: 5});

        render(<AppInstancePendingPromotionBanner appInstanceId="21" canManage={true} />);

        expect(screen.getByText(/2 changes were skipped\./)).toBeVisible();
        expect(screen.queryByText(/7 changes/)).not.toBeInTheDocument();
        expect(screen.queryByText(/wait for the deployment/)).not.toBeInTheDocument();
    });

    it('lists the warnings', () => {
        mockPendingPromotion({warnings: ['Binding stripe was kept', 'Workflow sync was retargeted']});

        render(<AppInstancePendingPromotionBanner appInstanceId="21" canManage={true} />);

        expect(screen.getByText('Binding stripe was kept')).toBeVisible();
        expect(screen.getByText('Workflow sync was retargeted')).toBeVisible();
    });

    it('drop calls the mutation and refreshes the instance and its promotion', async () => {
        const invalidateQueriesSpy = vi.spyOn(QueryClient.prototype, 'invalidateQueries');

        mockPendingPromotion({ciDeployRequired: true, deployment: null, status: 'BINDINGS_ONLY'});

        render(<AppInstancePendingPromotionBanner appInstanceId="21" canManage={true} />);

        await userEvent.click(screen.getByRole('button', {name: 'Drop pending changes'}));

        expect(dropMutation.mutate).toHaveBeenCalledWith({appInstanceId: '21'});

        dropMutation.triggerOnSuccess(true, {appInstanceId: '21'});

        expect(invalidateQueriesSpy).toHaveBeenCalledWith({
            queryKey: ['appInstancePromotionSource', {appInstanceId: '21'}],
        });
        expect(invalidateQueriesSpy).toHaveBeenCalledWith({queryKey: ['appInstance', {id: '21'}]});
    });

    it('dismiss calls the mutation and refreshes the instance and its promotion', async () => {
        const invalidateQueriesSpy = vi.spyOn(QueryClient.prototype, 'invalidateQueries');

        mockPendingPromotion({skipped: 1, status: 'FAILED'});

        render(<AppInstancePendingPromotionBanner appInstanceId="21" canManage={true} />);

        await userEvent.click(screen.getByRole('button', {name: 'Dismiss'}));

        expect(dismissMutation.mutate).toHaveBeenCalledWith({appInstanceId: '21', promotionId: '5'});

        dismissMutation.triggerOnSuccess(true, {appInstanceId: '21', promotionId: '5'});

        expect(invalidateQueriesSpy).toHaveBeenCalledWith({
            queryKey: ['appInstancePromotionSource', {appInstanceId: '21'}],
        });
        expect(invalidateQueriesSpy).toHaveBeenCalledWith({queryKey: ['appInstance', {id: '21'}]});
    });

    it('hides actions without APP_MANAGE', () => {
        mockPendingPromotion({ciDeployRequired: true, deployment: null, status: 'BINDINGS_ONLY'});

        const {unmount} = render(<AppInstancePendingPromotionBanner appInstanceId="21" canManage={false} />);

        expect(screen.getByText(/Deploy version v3 through CI/)).toBeVisible();
        expect(screen.queryByRole('button', {name: 'Drop pending changes'})).not.toBeInTheDocument();

        unmount();

        mockPendingPromotion({skipped: 1, status: 'FAILED'});

        render(<AppInstancePendingPromotionBanner appInstanceId="21" canManage={false} />);

        expect(screen.getByText(/Promotion of version v3 failed/)).toBeVisible();
        expect(screen.queryByRole('button', {name: 'Dismiss'})).not.toBeInTheDocument();
    });
});
