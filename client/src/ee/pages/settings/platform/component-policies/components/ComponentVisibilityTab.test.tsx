import {
    ComponentsTabCountSlot,
    ComponentsTabToolbarProvider,
    ComponentsTabToolbarSlot,
} from '@/ee/pages/settings/platform/components/components/ComponentsTabToolbar';
import {ComponentDefinitionKeys} from '@/shared/queries/platform/componentDefinitions.queries';
import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {render, screen} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {ReactNode} from 'react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import ComponentVisibilityTab from './ComponentVisibilityTab';

const {componentOperationPoliciesMock, getComponentDefinitionMock, updateComponentOperationPolicyMock} = vi.hoisted(
    () => ({
        componentOperationPoliciesMock: vi.fn(),
        getComponentDefinitionMock: vi.fn(),
        updateComponentOperationPolicyMock: vi.fn(),
    })
);

const mutateMock = vi.fn();
const updateComponentOperationPolicyMutateMock = vi.fn();

// eslint-disable-next-line @typescript-eslint/no-explicit-any
let latestUpdateComponentOperationPolicyMutationOptions: any;

// eslint-disable-next-line @typescript-eslint/no-explicit-any
let latestUpdateComponentPolicyMutationOptions: any;

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/middleware/graphql')>()),
    useComponentOperationPoliciesQuery: componentOperationPoliciesMock,
    useComponentPoliciesQuery: () => ({
        data: {
            componentPolicies: [
                {enabled: true, icon: null, name: 'mailchimp', title: 'Mailchimp', version: 1},
                {enabled: false, icon: null, name: 'slack', title: 'Slack', version: 1},
            ],
        },
        error: null,
        isLoading: false,
    }),
    useUpdateComponentOperationPolicyMutation: updateComponentOperationPolicyMock,
    // eslint-disable-next-line @typescript-eslint/no-explicit-any
    useUpdateComponentPolicyMutation: (options: any) => {
        latestUpdateComponentPolicyMutationOptions = options;

        return {mutate: mutateMock};
    },
}));

vi.mock('@/shared/queries/platform/componentDefinitions.queries', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/queries/platform/componentDefinitions.queries')>()),
    useGetComponentDefinitionQuery: getComponentDefinitionMock,
}));

const renderWithProviders = (ui: ReactNode) => {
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

    return {queryClient, ...renderResult};
};

describe('ComponentVisibilityTab', () => {
    beforeEach(() => {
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

    it('renders a switch per component reflecting enabled state', () => {
        renderWithProviders(<ComponentVisibilityTab />);

        const switches = screen.getAllByRole('switch');

        expect(switches).toHaveLength(2);
    });

    it('calls the mutation when a switch is toggled', async () => {
        renderWithProviders(<ComponentVisibilityTab />);

        const slackSwitch = screen.getByRole('switch', {name: /slack/i});

        await userEvent.click(slackSwitch);

        expect(mutateMock).toHaveBeenCalledWith(expect.objectContaining({enabled: true, name: 'slack'}));
    });

    it('expands a component row and disables an action', async () => {
        renderWithProviders(<ComponentVisibilityTab />);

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
        renderWithProviders(<ComponentVisibilityTab />);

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

        renderWithProviders(<ComponentVisibilityTab />);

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
        const {queryClient} = renderWithProviders(<ComponentVisibilityTab />);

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

    it('filters components by the search term', async () => {
        renderWithProviders(<ComponentVisibilityTab />);

        await userEvent.type(screen.getByRole('searchbox', {name: 'Search components'}), 'slack');

        expect(screen.getAllByRole('switch')).toHaveLength(1);
        expect(screen.getByRole('switch', {name: /slack/i})).toBeInTheDocument();
    });

    it('shows the component count and clears a search without matches', async () => {
        renderWithProviders(<ComponentVisibilityTab />);

        expect(screen.getByLabelText('2 components')).toBeInTheDocument();

        await userEvent.type(screen.getByRole('searchbox', {name: 'Search components'}), 'unknown');

        expect(screen.getByText('No components match “unknown”.')).toBeInTheDocument();

        const clearSearchButtons = screen.getAllByRole('button', {name: 'Clear search'});

        await userEvent.click(clearSearchButtons[clearSearchButtons.length - 1]);

        expect(screen.getAllByRole('switch')).toHaveLength(2);
    });

    it('optimistically updates a component policy and refetches on error', async () => {
        const {queryClient} = renderWithProviders(<ComponentVisibilityTab />);

        const invalidateQueriesSpy = vi.spyOn(queryClient, 'invalidateQueries');

        queryClient.setQueryData(['ComponentPolicies'], {
            componentPolicies: [
                {enabled: true, name: 'mailchimp'},
                {enabled: false, name: 'slack'},
            ],
        });

        const context = await latestUpdateComponentPolicyMutationOptions.onMutate({enabled: true, name: 'slack'});

        expect(context.previous.componentPolicies[1].enabled).toBe(false);
        expect(queryClient.getQueryData(['ComponentPolicies'])).toEqual({
            componentPolicies: [
                {enabled: true, name: 'mailchimp'},
                {enabled: true, name: 'slack'},
            ],
        });

        latestUpdateComponentPolicyMutationOptions.onError();

        expect(invalidateQueriesSpy).toHaveBeenCalledWith({queryKey: ['ComponentPolicies']});
    });

    it('leaves an empty component policies cache untouched on mutate', async () => {
        const {queryClient} = renderWithProviders(<ComponentVisibilityTab />);

        queryClient.removeQueries({queryKey: ['ComponentPolicies']});

        const context = await latestUpdateComponentPolicyMutationOptions.onMutate({enabled: true, name: 'slack'});

        expect(context.previous).toBeUndefined();
        expect(queryClient.getQueryData(['ComponentPolicies'])).toBeUndefined();
    });

    it('optimistically disables and re-enables an operation and rolls back on error', async () => {
        const {queryClient} = renderWithProviders(<ComponentVisibilityTab />);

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
        const {queryClient} = renderWithProviders(<ComponentVisibilityTab />);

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

        renderWithProviders(<ComponentVisibilityTab />);

        await userEvent.click(screen.getByLabelText('Expand mailchimp operations'));

        expect(await screen.findByText('Triggers')).toBeInTheDocument();
        expect(screen.queryByText('Actions')).not.toBeInTheDocument();
        expect(screen.getByLabelText('New Message')).toBeChecked();
    });
});
