import {getVariablesApi} from '@/shared/edition/variables/variablesApi';
import {renderHook} from '@testing-library/react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

const hoisted = vi.hoisted(() => ({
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
    useWorkspaceVariablesQuery: hoisted.useWorkspaceVariablesQuery,
}));

await import('../registerEditionModules');

const workspaceVariables = [{id: '2', name: 'WORKSPACE_URL', value: 'https://workspace'}];

describe('registerEditionModules variables API', () => {
    beforeEach(() => {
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
    });

    it('returns no variables and runs no query without a scope', () => {
        const {result} = renderHook(() => getVariablesApi().useWorkflowVariablesQuery(undefined, 1));

        expect(result.current.data).toBeUndefined();
        expect(hoisted.useWorkspaceVariablesQuery).toHaveBeenCalledWith(
            {environmentId: '1', workspaceId: ''},
            {enabled: false}
        );
    });
});
