import {authenticationStore} from '@/shared/stores/useAuthenticationStore';
import {environmentStore} from '@/shared/stores/useEnvironmentStore';
import {fireEvent, render, screen} from '@/shared/util/test-utils';
import {QueryClient} from '@tanstack/react-query';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import Variables from '../Variables';

interface MutationOptionsI {
    onError?: (error: unknown) => void;
    onSuccess?: (data: Record<string, unknown>) => void;
}

const hoisted = vi.hoisted(() => ({
    createMutate: vi.fn(),
    createOptions: undefined as MutationOptionsI | undefined,
    deleteMutate: vi.fn(),
    deleteOptions: undefined as MutationOptionsI | undefined,
    onError: vi.fn(),
    onSuccess: vi.fn(),
    queryVariables: vi.fn(),
    updateMutate: vi.fn(),
    updateOptions: undefined as MutationOptionsI | undefined,
}));

vi.mock('@/shared/middleware/graphql', () => ({
    useCreateEmbeddedVariableMutation: (options: MutationOptionsI) => {
        hoisted.createOptions = options;

        return {mutate: hoisted.createMutate};
    },
    useDeleteEmbeddedVariableMutation: (options: MutationOptionsI) => {
        hoisted.deleteOptions = options;

        return {mutate: hoisted.deleteMutate};
    },
    useEmbeddedVariablesQuery: (variables: Record<string, string>) => {
        hoisted.queryVariables(variables);

        return {
            data: {embeddedVariables: [{environmentId: '2', id: '1', name: 'API_URL', value: 'https://api'}]},
            error: null,
            isLoading: false,
        };
    },
    useUpdateEmbeddedVariableMutation: (options: MutationOptionsI) => {
        hoisted.updateOptions = options;

        return {mutate: hoisted.updateMutate};
    },
}));

vi.mock('@/ee/shared/components/variables/VariablesContent', async () => {
    const {useVariablesProvider} = await import('@/ee/shared/components/variables/providers/variablesProvider');

    const VariablesContentProbe = ({description, title}: {description: string; title: string}) => {
        const {
            canManage,
            useCreateVariableMutation,
            useDeleteVariableMutation,
            useUpdateVariableMutation,
            useVariablesQuery,
        } = useVariablesProvider();

        const mutationProps = {onError: hoisted.onError, onSuccess: hoisted.onSuccess};

        const createVariableMutation = useCreateVariableMutation(mutationProps);
        const deleteVariableMutation = useDeleteVariableMutation(mutationProps);
        const updateVariableMutation = useUpdateVariableMutation(mutationProps);

        const {data: variables} = useVariablesQuery();

        return (
            <div>
                <h1>{title}</h1>

                <p>{description}</p>

                <p>{canManage ? 'can manage' : 'read only'}</p>

                <p>{variables?.map((variable) => variable.name).join(',')}</p>

                <button onClick={() => createVariableMutation.mutate({name: 'NEW_NAME', value: 'new'})}>create</button>

                <button onClick={() => deleteVariableMutation.mutate({id: '1'})}>delete</button>

                <button onClick={() => updateVariableMutation.mutate({id: '1', name: 'API_URL', value: 'changed'})}>
                    update
                </button>
            </div>
        );
    };

    return {default: VariablesContentProbe};
});

describe('Embedded Variables', () => {
    beforeEach(() => {
        environmentStore.setState({currentEnvironmentId: 2});
        authenticationStore.setState({account: {authorities: ['ROLE_ADMIN'], login: 'user'}, authenticated: true});
    });

    afterEach(() => {
        vi.restoreAllMocks();
        vi.clearAllMocks();
    });

    it('queries the variables of the current scope and renders the page copy', () => {
        render(<Variables />);

        expect(hoisted.queryVariables).toHaveBeenCalledWith({environmentId: '2'});
        expect(screen.getByText('API_URL')).toBeInTheDocument();
        expect(screen.getByText('Variables')).toBeInTheDocument();
        expect(screen.getByText(/every integration workflow/)).toBeInTheDocument();
    });

    it('allows managing variables for a tenant admin', () => {
        render(<Variables />);

        expect(screen.getByText('can manage')).toBeInTheDocument();
    });

    it('is read only without the tenant admin authority', () => {
        authenticationStore.setState({account: {authorities: ['ROLE_USER'], login: 'user'}, authenticated: true});

        render(<Variables />);

        expect(screen.getByText('read only')).toBeInTheDocument();
    });

    it('sends create, update and delete mutations for the current scope', () => {
        render(<Variables />);

        fireEvent.click(screen.getByRole('button', {name: 'create'}));
        fireEvent.click(screen.getByRole('button', {name: 'update'}));
        fireEvent.click(screen.getByRole('button', {name: 'delete'}));

        expect(hoisted.createMutate).toHaveBeenCalledWith({
            environmentId: '2',
            input: {name: 'NEW_NAME', value: 'new'},
        });
        expect(hoisted.updateMutate).toHaveBeenCalledWith({
            environmentId: '2',
            id: '1',
            input: {name: 'API_URL', value: 'changed'},
        });
        expect(hoisted.deleteMutate).toHaveBeenCalledWith({environmentId: '2', id: '1'});
    });

    it('invalidates the variables query and forwards the result on success', () => {
        const invalidateQueriesSpy = vi.spyOn(QueryClient.prototype, 'invalidateQueries');

        render(<Variables />);

        hoisted.createOptions?.onSuccess?.({createEmbeddedVariable: {id: '2'}});
        hoisted.updateOptions?.onSuccess?.({updateEmbeddedVariable: {id: '1'}});
        hoisted.deleteOptions?.onSuccess?.({deleteEmbeddedVariable: true});

        expect(invalidateQueriesSpy).toHaveBeenCalledTimes(3);
        expect(invalidateQueriesSpy).toHaveBeenCalledWith({queryKey: ['embeddedVariables']});
        expect(hoisted.onSuccess).toHaveBeenNthCalledWith(1, {id: '2'});
        expect(hoisted.onSuccess).toHaveBeenNthCalledWith(2, {id: '1'});
        expect(hoisted.onSuccess).toHaveBeenNthCalledWith(3, true);
    });

    it('forwards mutation errors', () => {
        render(<Variables />);

        const error = new Error('failed');

        hoisted.createOptions?.onError?.(error);
        hoisted.updateOptions?.onError?.(error);
        hoisted.deleteOptions?.onError?.(error);

        expect(hoisted.onError).toHaveBeenCalledTimes(3);
        expect(hoisted.onError).toHaveBeenCalledWith(error);
    });
});
