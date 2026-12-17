import {getVariablesApi} from '@/shared/edition/variables/variablesApi';
import {renderHook} from '@testing-library/react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

const hoisted = vi.hoisted(() => ({
    useEmbeddedVariablesQuery: vi.fn(),
    useWorkspaceVariablesQuery: vi.fn(),
}));

vi.mock('@tanstack/react-query', () => ({
    useQueryClient: () => ({invalidateQueries: vi.fn()}),
}));

vi.mock('@/ee/shared/mutations/automation/projectGit.mutations', () => ({
    usePullProjectFromGitMutation: vi.fn(),
    useUpdateProjectGitConfigurationMutation: vi.fn(),
}));

vi.mock('@/ee/shared/mutations/automation/projectGit.queries', () => ({
    ProjectGitConfigurationKeys: {
        projectGitConfiguration: (id: number) => ['projectGitConfiguration', id],
        projectGitConfigurations: ['projectGitConfigurations'],
    },
    useGetProjectGitConfigurationQuery: vi.fn(),
    useGetWorkspaceProjectGitConfigurationsQuery: vi.fn(),
}));

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/middleware/graphql')>()),
    useEmbeddedVariablesQuery: hoisted.useEmbeddedVariablesQuery,
    useWorkspaceVariablesQuery: hoisted.useWorkspaceVariablesQuery,
}));

await import('../registerEditionModules');

const embeddedVariables = [{id: '1', name: 'EMBEDDED_URL', value: 'https://embedded'}];
const workspaceVariables = [{id: '2', name: 'WORKSPACE_URL', value: 'https://workspace'}];

describe('registerEditionModules variables API', () => {
    beforeEach(() => {
        hoisted.useEmbeddedVariablesQuery.mockReset();
        hoisted.useEmbeddedVariablesQuery.mockReturnValue({data: {embeddedVariables}});
        hoisted.useWorkspaceVariablesQuery.mockReset();
        hoisted.useWorkspaceVariablesQuery.mockReturnValue({data: {workspaceVariables}});
    });

    it('returns the workspace variables for a workspace scope', () => {
        const {result} = renderHook(() =>
            getVariablesApi().useWorkflowVariablesQuery({type: 'WORKSPACE', workspaceId: 5}, 2)
        );

        expect(result.current.data).toEqual(workspaceVariables);
        expect(hoisted.useWorkspaceVariablesQuery).toHaveBeenCalledWith(
            {environmentId: '2', workspaceId: '5'},
            {enabled: true}
        );
        expect(hoisted.useEmbeddedVariablesQuery).toHaveBeenCalledWith({environmentId: '2'}, {enabled: false});
    });

    it('returns the embedded variables for the embedded scope', () => {
        const {result} = renderHook(() => getVariablesApi().useWorkflowVariablesQuery({type: 'EMBEDDED'}, 1));

        expect(result.current.data).toEqual(embeddedVariables);
        expect(hoisted.useWorkspaceVariablesQuery).toHaveBeenCalledWith(
            {environmentId: '1', workspaceId: ''},
            {enabled: false}
        );
        expect(hoisted.useEmbeddedVariablesQuery).toHaveBeenCalledWith({environmentId: '1'}, {enabled: true});
    });

    it('returns no variables and runs no query without a scope', () => {
        const {result} = renderHook(() => getVariablesApi().useWorkflowVariablesQuery(undefined, 1));

        expect(result.current.data).toBeUndefined();
        expect(hoisted.useWorkspaceVariablesQuery).toHaveBeenCalledWith(
            {environmentId: '1', workspaceId: ''},
            {enabled: false}
        );
        expect(hoisted.useEmbeddedVariablesQuery).toHaveBeenCalledWith({environmentId: '1'}, {enabled: false});
    });
});
