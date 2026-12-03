import {WebSearchProvidersQuery} from '@/shared/middleware/graphql';
import {environmentStore} from '@/shared/stores/useEnvironmentStore';
import {createTestQueryClientWrapper} from '@/shared/util/test-utils';
import {act, fireEvent, render, screen} from '@testing-library/react';
import {ReactNode} from 'react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import WebSearchProviders from '../WebSearchProviders';

const brave: WebSearchProvidersQuery['webSearchProviders'][number] = {
    apiKeyFromProperties: false,
    baseUrl: 'https://api.search.brave.com/res/v1',
    defaultBaseUrl: 'https://api.search.brave.com/res/v1',
    description: 'Fast web search that returns ranked result snippets.',
    enabled: true,
    icon: null,
    label: 'Brave Search',
    maskedApiKey: '********1234',
    name: 'brave',
};

vi.mock('@/shared/layout/Header', () => ({
    default: () => null,
}));

vi.mock('@/shared/layout/LayoutContainer', () => ({
    default: ({children}: {children: ReactNode}) => <div>{children}</div>,
}));

vi.mock('@/shared/middleware/graphql', () => ({
    useDeleteWebSearchProviderMutation: () => ({isPending: false, mutate: vi.fn()}),
    useEnableWebSearchProviderMutation: () => ({isPending: false, mutate: vi.fn()}),
    useTestWebSearchProviderMutation: () => ({isPending: false, mutate: vi.fn(), reset: vi.fn()}),
    useUpdateWebSearchProviderMutation: () => ({isPending: false, mutate: vi.fn()}),
    useWebSearchProvidersQuery: () => ({data: {webSearchProviders: [brave]}, error: null, isLoading: false}),
}));

describe('WebSearchProviders', () => {
    beforeEach(() => {
        environmentStore.setState({currentEnvironmentId: 1});
    });

    it('drops a key typed for one environment when the user switches to another', () => {
        const QueryClientWrapper = createTestQueryClientWrapper();

        render(<WebSearchProviders />, {
            wrapper: ({children}: {children: ReactNode}) => <QueryClientWrapper>{children}</QueryClientWrapper>,
        });

        fireEvent.click(screen.getByText('Brave Search'));
        fireEvent.click(screen.getByRole('button', {name: 'Edit'}));
        fireEvent.change(screen.getByLabelText('API Key'), {target: {value: 'typed-for-development'}});

        act(() => {
            environmentStore.setState({currentEnvironmentId: 2});
        });

        expect(screen.queryByDisplayValue('typed-for-development')).not.toBeInTheDocument();
    });
});
