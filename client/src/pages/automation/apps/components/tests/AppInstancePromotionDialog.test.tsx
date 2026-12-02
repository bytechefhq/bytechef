import {render} from '@/shared/util/test-utils';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {describe, expect, it, vi} from 'vitest';

import AppInstancePromotionDialog from '../AppInstancePromotionDialog';

const hoisted = vi.hoisted(() => ({
    onPromoted: undefined as ((result: {targetId: string}) => void) | undefined,
}));

vi.mock('@/ee/shared/components/environment-promotion/EnvironmentPromotionDialog', () => ({
    default: (props: {onPromoted: (result: {targetId: string}) => void}) => {
        hoisted.onPromoted = props.onPromoted;

        return null;
    },
}));

describe('AppInstancePromotionDialog', () => {
    it("invalidates the target instance's pending promotion after promote", () => {
        const queryClient = new QueryClient();

        const invalidateQueries = vi.spyOn(queryClient, 'invalidateQueries');

        render(
            <QueryClientProvider client={queryClient}>
                <AppInstancePromotionDialog
                    appInstance={{environmentId: '0', id: '21', name: 'crm-dev'}}
                    onClose={vi.fn()}
                />
            </QueryClientProvider>
        );

        hoisted.onPromoted?.({targetId: '31'});

        expect(invalidateQueries).toHaveBeenCalledWith({queryKey: ['appInstance', {id: '31'}]});
        expect(invalidateQueries).toHaveBeenCalledWith({
            queryKey: ['appInstancePromotionSource', {appInstanceId: '31'}],
        });
    });
});
