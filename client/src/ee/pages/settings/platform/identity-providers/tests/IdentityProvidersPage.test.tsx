import {useIdentityProviderDialogStore} from '@/ee/pages/settings/platform/identity-providers/stores/useIdentityProviderDialogStore';
import {render, resetAll, screen, userEvent, windowResizeObserver} from '@/shared/util/test-utils';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import IdentityProvidersPage from '../IdentityProvidersPage';

const hoisted = vi.hoisted(() => ({
    mockUseIdentityProvidersQuery: vi.fn(),
}));

vi.mock('@/shared/middleware/graphql', async () => {
    const actual = await vi.importActual<Record<string, unknown>>('@/shared/middleware/graphql');

    return {
        ...actual,
        useCreateIdentityProviderMutation: () => ({isPending: false, mutate: vi.fn()}),
        useDeleteIdentityProviderMutation: () => ({isPending: false, mutate: vi.fn()}),
        useIdentityProvidersQuery: hoisted.mockUseIdentityProvidersQuery,
        useUpdateIdentityProviderMutation: () => ({isPending: false, mutate: vi.fn()}),
    };
});

beforeEach(() => {
    windowResizeObserver();

    useIdentityProviderDialogStore.setState({identityProvider: null, open: false});

    hoisted.mockUseIdentityProvidersQuery.mockReturnValue({
        data: {identityProviders: []},
        error: null,
        isLoading: false,
    });
});

afterEach(() => {
    resetAll();
    vi.clearAllMocks();
});

describe('IdentityProvidersPage', () => {
    it('shows the first-run card with a docs link and opens the add dialog from it', async () => {
        render(<IdentityProvidersPage />);

        expect(screen.getByText('No Identity Providers')).toBeInTheDocument();
        expect(screen.getByRole('link', {name: /How identity providers work/})).toHaveAttribute(
            'href',
            'https://docs.bytechef.io/platform/settings/identity-providers'
        );
        expect(screen.getAllByRole('button', {name: 'Add Identity Provider'})).toHaveLength(1);

        await userEvent.click(screen.getByRole('button', {name: 'Add Identity Provider'}));

        expect(useIdentityProviderDialogStore.getState().open).toBe(true);
    });
});
