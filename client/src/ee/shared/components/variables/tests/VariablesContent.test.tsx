import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {Variable} from '@/shared/middleware/graphql';
import {fireEvent, render, screen, userEvent, waitFor} from '@/shared/util/test-utils';
import {type Mock, beforeEach, describe, expect, it, vi} from 'vitest';

import VariablesContent from '../VariablesContent';
import {VariablesProvider, VariablesProviderStateI, useVariablesProvider} from '../providers/variablesProvider';
import {useVariablesStore} from '../stores/useVariablesStore';

vi.mock('@/shared/components/EnvironmentSelect', () => ({default: () => <div>env-select</div>}));

const variables: Variable[] = [{environmentId: '0', id: '1', name: 'API_URL', value: 'https://api'}];

beforeEach(() => {
    useVariablesStore.setState({currentVariable: undefined, showDeleteDialog: false, showEditDialog: false});
});

interface MutationSpiesI {
    create: Mock<(input: unknown) => void>;
    delete: Mock<(input: unknown) => void>;
    update: Mock<(input: unknown) => void>;
}

const createMutationSpies = (): MutationSpiesI => ({
    create: vi.fn<(input: unknown) => void>(),
    delete: vi.fn<(input: unknown) => void>(),
    update: vi.fn<(input: unknown) => void>(),
});

const renderContent = (
    canManage = true,
    data: Variable[] = variables,
    mutationSpies: MutationSpiesI = createMutationSpies(),
    isPending = false
) => {
    const value: VariablesProviderStateI = {
        canManage,
        useCreateVariableMutation: (props) => ({
            isPending,
            mutate: (input) => {
                mutationSpies.create(input);

                props?.onSuccess?.(input);
            },
        }),
        useDeleteVariableMutation: (props) => ({
            isPending,
            mutate: (input) => {
                mutationSpies.delete(input);

                props?.onSuccess?.(input);
            },
        }),
        useUpdateVariableMutation: (props) => ({
            isPending,
            mutate: (input) => {
                mutationSpies.update(input);

                props?.onSuccess?.(input);
            },
        }),
        useVariablesQuery: () => ({data, error: null, isLoading: false}),
    };

    return render(
        <TooltipProvider>
            <VariablesProvider value={value}>
                <VariablesContent description="d" title="Variables" />
            </VariablesProvider>
        </TooltipProvider>
    );
};

describe('VariablesContent', () => {
    it('titles the page with a Beta badge', () => {
        renderContent();

        expect(screen.getByText('Variables')).toBeInTheDocument();
        expect(screen.getByText('Beta')).toBeInTheDocument();
    });

    it('lists variables with their reference expression', () => {
        renderContent();

        expect(screen.getByText('API_URL')).toBeInTheDocument();
        expect(screen.getByText('${vars.API_URL}')).toBeInTheDocument();
    });

    it('shows the empty state with a create button', () => {
        renderContent(true, []);

        expect(screen.getByText('No Variables')).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'New Variable'})).toBeInTheDocument();
    });

    it('hides create and row actions without manage permission', () => {
        renderContent(false);

        expect(screen.queryByRole('button', {name: 'New Variable'})).not.toBeInTheDocument();
        expect(screen.queryByLabelText('Variable actions')).not.toBeInTheDocument();
    });

    it('validates the name in the dialog', async () => {
        renderContent();

        await userEvent.click(screen.getByRole('button', {name: 'New Variable'}));
        await userEvent.type(screen.getByLabelText('Name'), '1bad');
        await userEvent.click(screen.getByRole('button', {name: 'Save'}));

        expect(await screen.findByText(/must start with a letter or underscore/i)).toBeInTheDocument();
    });

    it('validates the value length in the dialog', async () => {
        renderContent();

        await userEvent.click(screen.getByRole('button', {name: 'New Variable'}));
        await userEvent.type(screen.getByLabelText('Name'), 'GOOD_NAME');
        fireEvent.change(screen.getByLabelText('Value'), {target: {value: 'a'.repeat(4097)}});
        await userEvent.click(screen.getByRole('button', {name: 'Save'}));

        expect(await screen.findByText(/cannot be longer than 4096 characters/i)).toBeInTheDocument();
    });

    it('truncates a long value and reveals the full value in a tooltip on hover', async () => {
        const longValue = 'x'.repeat(80);

        renderContent(true, [{environmentId: '0', id: '1', name: 'LONG_VALUE', value: longValue}]);

        const truncated = `${longValue.slice(0, 60)}…`;

        expect(screen.getByText(truncated)).toBeInTheDocument();
        expect(screen.queryByText(longValue)).not.toBeInTheDocument();

        await userEvent.hover(screen.getByText(truncated));

        expect(await screen.findByText(longValue)).toBeInTheDocument();
    });

    it('creates a variable from the dialog and closes it', async () => {
        const mutationSpies = createMutationSpies();

        renderContent(true, [], mutationSpies);

        await userEvent.click(screen.getByRole('button', {name: 'New Variable'}));
        await userEvent.type(screen.getByLabelText('Name'), 'NEW_NAME');
        await userEvent.type(screen.getByLabelText('Value'), 'new value');

        expect(screen.getByText('Reference it as ${vars.NEW_NAME}')).toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: 'Save'}));

        await waitFor(() => {
            expect(mutationSpies.create).toHaveBeenCalledWith({name: 'NEW_NAME', value: 'new value'});
        });

        expect(mutationSpies.update).not.toHaveBeenCalled();
        expect(useVariablesStore.getState().showEditDialog).toBe(false);
    });

    it('creates a variable from the header button when variables exist and closes the dialog', async () => {
        const mutationSpies = createMutationSpies();

        renderContent(true, variables, mutationSpies);

        await userEvent.click(screen.getByRole('button', {name: 'New Variable'}));
        await userEvent.type(screen.getByLabelText('Name'), 'SECOND');
        await userEvent.click(screen.getByRole('button', {name: 'Save'}));

        await waitFor(() => {
            expect(mutationSpies.create).toHaveBeenCalledWith({name: 'SECOND', value: ''});
        });

        await waitFor(() => {
            expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
        });
    });

    it('disables saving while the save is in flight', async () => {
        useVariablesStore.setState({showEditDialog: true});

        renderContent(true, variables, createMutationSpies(), true);

        expect(screen.getByRole('button', {name: 'Save'})).toBeDisabled();
    });

    it('disables deleting while the delete is in flight', () => {
        useVariablesStore.setState({currentVariable: variables[0], showDeleteDialog: true});

        renderContent(true, variables, createMutationSpies(), true);

        expect(screen.getByRole('button', {name: 'Delete'})).toBeDisabled();
    });

    it('edits a variable from the row actions', async () => {
        const mutationSpies = createMutationSpies();

        renderContent(true, variables, mutationSpies);

        await userEvent.click(screen.getByLabelText('Variable actions'));
        await userEvent.click(await screen.findByRole('menuitem', {name: 'Edit'}));

        expect(await screen.findByText('Edit Variable')).toBeInTheDocument();
        expect(screen.getByLabelText('Name')).toHaveValue('API_URL');

        await userEvent.clear(screen.getByLabelText('Value'));
        await userEvent.type(screen.getByLabelText('Value'), 'https://changed');
        await userEvent.click(screen.getByRole('button', {name: 'Save'}));

        await waitFor(() => {
            expect(mutationSpies.update).toHaveBeenCalledWith({id: '1', name: 'API_URL', value: 'https://changed'});
        });

        expect(useVariablesStore.getState().currentVariable).toBeUndefined();
    });

    it('closes the dialog on cancel without saving', async () => {
        const mutationSpies = createMutationSpies();

        renderContent(true, [], mutationSpies);

        await userEvent.click(screen.getByRole('button', {name: 'New Variable'}));
        await userEvent.click(screen.getByRole('button', {name: 'Cancel'}));

        await waitFor(() => {
            expect(screen.queryByLabelText('Name')).not.toBeInTheDocument();
        });

        expect(mutationSpies.create).not.toHaveBeenCalled();
        expect(useVariablesStore.getState().showEditDialog).toBe(false);
    });

    it('deletes a variable after confirmation', async () => {
        const mutationSpies = createMutationSpies();

        renderContent(true, variables, mutationSpies);

        await userEvent.click(screen.getByLabelText('Variable actions'));
        await userEvent.click(await screen.findByRole('menuitem', {name: 'Delete'}));

        expect(await screen.findByText(/Are you sure you want to delete "API_URL"/)).toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: 'Delete'}));

        await waitFor(() => {
            expect(mutationSpies.delete).toHaveBeenCalledWith({id: '1'});
        });

        expect(useVariablesStore.getState().showDeleteDialog).toBe(false);
    });

    it('closes the delete dialog on cancel without deleting', async () => {
        const mutationSpies = createMutationSpies();

        renderContent(true, variables, mutationSpies);

        await userEvent.click(screen.getByLabelText('Variable actions'));
        await userEvent.click(await screen.findByRole('menuitem', {name: 'Delete'}));
        await userEvent.click(await screen.findByRole('button', {name: 'Cancel'}));

        await waitFor(() => {
            expect(useVariablesStore.getState().showDeleteDialog).toBe(false);
        });

        expect(mutationSpies.delete).not.toHaveBeenCalled();
        expect(useVariablesStore.getState().currentVariable).toBeUndefined();
    });

    it('shows the last modified date', () => {
        const lastModifiedDate = '2026-01-02T03:04:05';

        renderContent(true, [{...variables[0], lastModifiedDate}]);

        expect(
            screen.getByText(
                `${new Date(lastModifiedDate).toLocaleDateString()} ${new Date(lastModifiedDate).toLocaleTimeString()}`
            )
        ).toBeInTheDocument();
    });

    it('throws when the provider hook is used outside a provider', () => {
        const consoleErrorSpy = vi.spyOn(console, 'error').mockImplementation(() => {});

        const ProviderConsumer = () => {
            useVariablesProvider();

            return null;
        };

        expect(() => render(<ProviderConsumer />)).toThrow(
            'useVariablesProvider must be used within a VariablesProvider'
        );

        consoleErrorSpy.mockRestore();
    });
});
