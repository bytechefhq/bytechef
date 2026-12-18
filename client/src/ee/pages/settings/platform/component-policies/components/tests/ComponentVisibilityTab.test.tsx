import {
    ComponentsTabCountSlot,
    ComponentsTabToolbarProvider,
    ComponentsTabToolbarSlot,
} from '@/ee/pages/settings/platform/components/components/ComponentsTabToolbar';
import {type ComponentPoliciesQueryVariables} from '@/shared/middleware/graphql';
import {ComponentDefinitionKeys} from '@/shared/queries/platform/componentDefinitions.queries';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {act, render, screen, waitFor} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {ReactNode} from 'react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import ComponentVisibilityTab from '../ComponentVisibilityTab';

const {
    componentOperationPoliciesMock,
    fetchComponentPolicies,
    getComponentDefinitionMock,
    updateComponentOperationPolicyMock,
} = vi.hoisted(() => ({
    componentOperationPoliciesMock: vi.fn(),
    fetchComponentPolicies: vi.fn(),
    getComponentDefinitionMock: vi.fn(),
    updateComponentOperationPolicyMock: vi.fn(),
}));

const mutateMock = vi.fn();
const updateComponentOperationPolicyMutateMock = vi.fn();

// eslint-disable-next-line @typescript-eslint/no-explicit-any
let latestUpdateComponentOperationPolicyMutationOptions: any;

// eslint-disable-next-line @typescript-eslint/no-explicit-any
let latestUpdateComponentPolicyMutationOptions: any;

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/middleware/graphql')>()),
    useComponentOperationPoliciesQuery: componentOperationPoliciesMock,
    useUpdateComponentOperationPolicyMutation: updateComponentOperationPolicyMock,
    // eslint-disable-next-line @typescript-eslint/no-explicit-any
    useUpdateComponentPolicyMutation: (options: any) => {
        latestUpdateComponentPolicyMutationOptions = options;

        return {mutate: mutateMock};
    },
}));

vi.mock('@/shared/middleware/graphqlFetcher', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/middleware/graphqlFetcher')>()),
    fetcher: (_document: unknown, variables: ComponentPoliciesQueryVariables) => () =>
        fetchComponentPolicies(variables),
}));

vi.mock('@/shared/queries/platform/componentDefinitions.queries', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/queries/platform/componentDefinitions.queries')>()),
    useGetComponentDefinitionQuery: getComponentDefinitionMock,
}));

const COMPONENT_POLICIES = [
    {enabled: true, icon: null, name: 'mailchimp', title: 'Mailchimp', version: 1},
    {enabled: false, icon: null, name: 'slack', title: 'Slack', version: 1},
];

const mockComponentPolicies = (componentPolicies: {name: string; title: string}[]) =>
    fetchComponentPolicies.mockImplementation(
        async ({pageNumber, pageSize, search}: ComponentPoliciesQueryVariables) => {
            const matches = componentPolicies.filter(({title}) =>
                title.toLowerCase().includes((search ?? '').toLowerCase())
            );

            return {
                componentPolicies: {
                    content: matches.slice(pageNumber * pageSize, (pageNumber + 1) * pageSize),
                    number: pageNumber,
                    totalElements: matches.length,
                    totalPages: Math.ceil(matches.length / pageSize),
                },
            };
        }
    );

const createManyComponentPolicies = (count: number) =>
    Array.from({length: count}, (_, index) => ({
        ...COMPONENT_POLICIES[0],
        name: `component${index}`,
        title: `Component ${index}`,
    }));

let showLoadMoreRow: (() => void) | undefined;

class IntersectionObserverMock {
    constructor(callback: (entries: {isIntersecting: boolean}[]) => void) {
        showLoadMoreRow = () => callback([{isIntersecting: true}]);
    }

    disconnect() {
        showLoadMoreRow = undefined;
    }

    observe() {}

    unobserve() {}
}

const renderWithProviders = async (ui: ReactNode) => {
    const queryClient = new QueryClient({
        defaultOptions: {
            mutations: {
                retry: false,
            },
            queries: {
                retry: false,
            },
        },
    });

    const renderResult = render(
        <QueryClientProvider client={queryClient}>
            <ComponentsTabToolbarProvider>
                <ComponentsTabCountSlot />

                <ComponentsTabToolbarSlot />

                {ui}
            </ComponentsTabToolbarProvider>
        </QueryClientProvider>
    );

    await screen.findAllByRole('switch');

    return {queryClient, ...renderResult};
};

describe('ComponentVisibilityTab', () => {
    beforeEach(() => {
        vi.stubGlobal('IntersectionObserver', IntersectionObserverMock);

        mockComponentPolicies(COMPONENT_POLICIES);
        mutateMock.mockClear();
        updateComponentOperationPolicyMutateMock.mockClear();

        latestUpdateComponentOperationPolicyMutationOptions = undefined;
        latestUpdateComponentPolicyMutationOptions = undefined;

        updateComponentOperationPolicyMock.mockReset().mockImplementation((options) => {
            latestUpdateComponentOperationPolicyMutationOptions = options;

            return {mutate: updateComponentOperationPolicyMutateMock};
        });

        componentOperationPoliciesMock.mockReset().mockReturnValue({
            data: {componentOperationPolicies: []},
        });

        getComponentDefinitionMock.mockReset().mockReturnValue({
            data: {
                actions: [{name: 'sendMessage', title: 'Send Message'}],
                triggers: [],
            },
        });
    });

    it('renders a switch per component reflecting enabled state', async () => {
        await renderWithProviders(<ComponentVisibilityTab />);

        const switches = screen.getAllByRole('switch');

        expect(switches).toHaveLength(2);
    });

    it('calls the mutation when a switch is toggled', async () => {
        await renderWithProviders(<ComponentVisibilityTab />);

        const slackSwitch = screen.getByRole('switch', {name: /slack/i});

        await userEvent.click(slackSwitch);

        expect(mutateMock).toHaveBeenCalledWith(expect.objectContaining({enabled: true, name: 'slack'}));
    });

    it('expands a component row and disables an action', async () => {
        await renderWithProviders(<ComponentVisibilityTab />);

        await userEvent.click(screen.getByLabelText('Expand mailchimp operations'));

        const actionSwitch = await screen.findByLabelText('Send Message');

        await userEvent.click(actionSwitch);

        expect(updateComponentOperationPolicyMutateMock).toHaveBeenCalledWith(
            expect.objectContaining({
                componentName: 'mailchimp',
                enabled: false,
                operationName: 'sendMessage',
                operationType: 'ACTION',
            })
        );
    });

    it('disables operation switches and dims the label when the component master toggle is off', async () => {
        await renderWithProviders(<ComponentVisibilityTab />);

        await userEvent.click(screen.getByLabelText('Expand slack operations'));

        const actionSwitch = await screen.findByLabelText('Send Message');

        expect(actionSwitch).toBeDisabled();

        const actionLabel = await screen.findByText('Send Message');

        expect(actionLabel).toHaveClass('text-muted-foreground');
    });

    it('renders a deny-listed operation absent from the definition and re-enables it', async () => {
        componentOperationPoliciesMock.mockReturnValue({
            data: {
                componentOperationPolicies: [
                    {componentName: 'mailchimp', operationName: 'legacyAction', operationType: 'ACTION'},
                ],
            },
        });

        await renderWithProviders(<ComponentVisibilityTab />);

        await userEvent.click(screen.getByLabelText('Expand mailchimp operations'));

        const legacyActionSwitch = await screen.findByLabelText('legacyAction');

        expect(legacyActionSwitch).not.toBeChecked();

        await userEvent.click(legacyActionSwitch);

        expect(updateComponentOperationPolicyMutateMock).toHaveBeenCalledWith(
            expect.objectContaining({
                componentName: 'mailchimp',
                enabled: true,
                operationName: 'legacyAction',
                operationType: 'ACTION',
            })
        );
    });

    it('invalidates both the operation policies and the component definition on a successful toggle', async () => {
        const {queryClient} = await renderWithProviders(<ComponentVisibilityTab />);

        const invalidateQueriesSpy = vi.spyOn(queryClient, 'invalidateQueries');

        await userEvent.click(screen.getByLabelText('Expand mailchimp operations'));

        await screen.findByLabelText('Send Message');

        latestUpdateComponentOperationPolicyMutationOptions?.onSuccess?.();

        expect(invalidateQueriesSpy).toHaveBeenCalledWith({
            queryKey: ['ComponentOperationPolicies', {componentName: 'mailchimp'}],
        });
        expect(invalidateQueriesSpy).toHaveBeenCalledWith({
            queryKey: ComponentDefinitionKeys.componentDefinition({componentName: 'mailchimp', componentVersion: 1}),
        });
    });

    it('searches the whole catalog on the server', async () => {
        mockComponentPolicies([...createManyComponentPolicies(60), COMPONENT_POLICIES[1]]);

        await renderWithProviders(<ComponentVisibilityTab />);

        expect(screen.queryByRole('switch', {name: 'Slack'})).not.toBeInTheDocument();

        await userEvent.type(screen.getByRole('searchbox', {name: 'Search components'}), 'slack');

        expect(await screen.findByRole('switch', {name: 'Slack'})).toBeInTheDocument();
        expect(screen.getAllByRole('switch')).toHaveLength(1);
        expect(fetchComponentPolicies).toHaveBeenLastCalledWith({pageNumber: 0, pageSize: 50, search: 'slack'});
    });

    it('shows the component count and clears a search without matches', async () => {
        await renderWithProviders(<ComponentVisibilityTab />);

        expect(screen.getByLabelText('2 components')).toBeInTheDocument();

        await userEvent.type(screen.getByRole('searchbox', {name: 'Search components'}), 'unknown');

        expect(await screen.findByText('No components match “unknown”.')).toBeInTheDocument();

        const clearSearchButtons = screen.getAllByRole('button', {name: 'Clear search'});

        await userEvent.click(clearSearchButtons[clearSearchButtons.length - 1]);

        expect(await screen.findAllByRole('switch')).toHaveLength(2);
    });

    it('loads the next page only once the end of the list is reached', async () => {
        mockComponentPolicies(createManyComponentPolicies(60));

        await renderWithProviders(<ComponentVisibilityTab />);

        expect(screen.getAllByRole('switch')).toHaveLength(50);
        expect(screen.getByLabelText('60 components')).toBeInTheDocument();
        expect(fetchComponentPolicies).toHaveBeenCalledTimes(1);

        act(() => showLoadMoreRow?.());

        await waitFor(() => expect(screen.getAllByRole('switch')).toHaveLength(60));

        expect(fetchComponentPolicies).toHaveBeenLastCalledWith({pageNumber: 1, pageSize: 50, search: undefined});
        expect(screen.queryByLabelText('Loading more components')).not.toBeInTheDocument();
    });

    it('keeps the loaded components and offers a retry when the next page fails', async () => {
        mockComponentPolicies(createManyComponentPolicies(60));

        await renderWithProviders(<ComponentVisibilityTab />);

        fetchComponentPolicies.mockRejectedValueOnce(new Error('failed'));

        act(() => showLoadMoreRow?.());

        const loadMoreButton = await screen.findByRole('button', {name: 'Load more components'});

        expect(screen.getAllByRole('switch')).toHaveLength(50);

        await userEvent.click(loadMoreButton);

        await waitFor(() => expect(screen.getAllByRole('switch')).toHaveLength(60));
    });

    it('optimistically updates a component policy and refetches on error', async () => {
        const {queryClient} = await renderWithProviders(<ComponentVisibilityTab />);

        const invalidateQueriesSpy = vi.spyOn(queryClient, 'invalidateQueries');

        expect(screen.getByRole('switch', {name: 'Slack'})).not.toBeChecked();

        await act(() => latestUpdateComponentPolicyMutationOptions.onMutate({enabled: true, name: 'slack'}));

        await waitFor(() => expect(screen.getByRole('switch', {name: 'Slack'})).toBeChecked());

        act(() => latestUpdateComponentPolicyMutationOptions.onError());

        expect(invalidateQueriesSpy).toHaveBeenCalledWith({queryKey: ['ComponentPolicies']});

        await waitFor(() => expect(screen.getByRole('switch', {name: 'Slack'})).not.toBeChecked());
    });

    it('optimistically disables and re-enables an operation and rolls back on error', async () => {
        const {queryClient} = await renderWithProviders(<ComponentVisibilityTab />);

        await userEvent.click(screen.getByLabelText('Expand mailchimp operations'));

        await screen.findByLabelText('Send Message');

        const operationPoliciesQueryKey = ['ComponentOperationPolicies', {componentName: 'mailchimp'}];
        const initialData = {
            componentOperationPolicies: [
                {componentName: 'mailchimp', operationName: 'legacyAction', operationType: 'ACTION'},
            ],
        };

        queryClient.setQueryData(operationPoliciesQueryKey, initialData);

        const disableContext = await latestUpdateComponentOperationPolicyMutationOptions.onMutate({
            enabled: false,
            operationName: 'sendMessage',
            operationType: 'ACTION',
        });

        expect(disableContext.previous).toEqual(initialData);
        expect(queryClient.getQueryData(operationPoliciesQueryKey)).toEqual({
            componentOperationPolicies: [
                {componentName: 'mailchimp', operationName: 'legacyAction', operationType: 'ACTION'},
                {componentName: 'mailchimp', operationName: 'sendMessage', operationType: 'ACTION'},
            ],
        });

        await latestUpdateComponentOperationPolicyMutationOptions.onMutate({
            enabled: true,
            operationName: 'legacyAction',
            operationType: 'ACTION',
        });

        expect(queryClient.getQueryData(operationPoliciesQueryKey)).toEqual({
            componentOperationPolicies: [
                {componentName: 'mailchimp', operationName: 'sendMessage', operationType: 'ACTION'},
            ],
        });

        latestUpdateComponentOperationPolicyMutationOptions.onError(new Error('failed'), {}, disableContext);

        expect(queryClient.getQueryData(operationPoliciesQueryKey)).toEqual(initialData);
    });

    it('skips the operation rollback when there is no previous cache entry', async () => {
        const {queryClient} = await renderWithProviders(<ComponentVisibilityTab />);

        await userEvent.click(screen.getByLabelText('Expand mailchimp operations'));

        await screen.findByLabelText('Send Message');

        const operationPoliciesQueryKey = ['ComponentOperationPolicies', {componentName: 'mailchimp'}];

        const context = await latestUpdateComponentOperationPolicyMutationOptions.onMutate({
            enabled: false,
            operationName: 'sendMessage',
            operationType: 'ACTION',
        });

        expect(queryClient.getQueryData(operationPoliciesQueryKey)).toBeUndefined();

        latestUpdateComponentOperationPolicyMutationOptions.onError(new Error('failed'), {}, context);

        expect(queryClient.getQueryData(operationPoliciesQueryKey)).toBeUndefined();
    });

    it('lists triggers from the component definition', async () => {
        getComponentDefinitionMock.mockReturnValue({
            data: {
                actions: [],
                triggers: [{name: 'newMessage', title: 'New Message'}],
            },
        });

        await renderWithProviders(<ComponentVisibilityTab />);

        await userEvent.click(screen.getByLabelText('Expand mailchimp operations'));

        expect(await screen.findByText('Triggers')).toBeInTheDocument();
        expect(screen.queryByText('Actions')).not.toBeInTheDocument();
        expect(screen.getByLabelText('New Message')).toBeChecked();
    });
});
