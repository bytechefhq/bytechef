import {type AiAutoMemoryI, type AiAutoMemoryPrincipalI} from '@/pages/automation/ai/memories/hooks/useAiAutoMemories';
import {type FilterGroupI} from '@/shared/components/filters/FilterMenu';
import {act, renderHook} from '@testing-library/react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import useMemoryFilters from '../useMemoryFilters';
import {type MemoryOwnerType} from '../useOwnedAiAutoMemories';

const {mocks} = vi.hoisted(() => ({
    mocks: {
        agentsQuery: vi.fn(),
        isAdmin: false,
        memoriesQuery: vi.fn(),
        principalsQuery: vi.fn(),
    },
}));

vi.mock('@/pages/automation/ai/memories/hooks/useAiAutoMemories', () => ({
    useAiAutoMemoriesQuery: mocks.memoriesQuery,
    useAiAutoMemoryPrincipalsQuery: mocks.principalsQuery,
}));

vi.mock('@/pages/automation/stores/useWorkspaceStore', () => ({
    useWorkspaceStore: (selector: (state: {currentWorkspaceId: number}) => unknown) =>
        selector({currentWorkspaceId: 7}),
}));

vi.mock('@/shared/hooks/useIsTenantAdmin', () => ({useIsTenantAdmin: () => mocks.isAdmin}));

vi.mock('@/shared/middleware/graphql', () => ({useAiAgentsQuery: mocks.agentsQuery}));

vi.mock('@/shared/stores/useAuthenticationStore', () => ({
    useAuthenticationStore: (selector: (state: {account: {id: number}}) => unknown) => selector({account: {id: 42}}),
}));

vi.mock('@/shared/stores/useEnvironmentStore', () => ({
    useEnvironmentStore: (selector: (state: {currentEnvironmentId: number}) => unknown) =>
        selector({currentEnvironmentId: 0}),
}));

const OWN_MEMORY = {id: 1, principalId: 42, principalType: 'USER'} as AiAutoMemoryI;
const OTHER_USER_MEMORY = {id: 2, principalId: 43, principalType: 'USER'} as AiAutoMemoryI;
const SALES_MEMORY = {
    id: 3,
    principalId: 5,
    principalType: 'PROJECT_DEPLOYMENT',
    workflowUuid: 'sales-uuid',
} as AiAutoMemoryI;
const SUPPORT_MEMORY = {...SALES_MEMORY, id: 4, workflowUuid: 'support-uuid'} as AiAutoMemoryI;
const UNKNOWN_AGENT_MEMORY = {...SALES_MEMORY, id: 5, workflowUuid: null} as AiAutoMemoryI;

const PRINCIPALS: AiAutoMemoryPrincipalI[] = [
    {label: 'My memories', memoryCount: 1, principalId: 42, principalType: 'USER'},
    {label: 'Ana', memoryCount: 1, principalId: 43, principalType: 'USER'},
    {label: 'Sales', memoryCount: 3, principalId: 5, principalType: 'PROJECT_DEPLOYMENT'},
];

const render = (owner: MemoryOwnerType) => renderHook(() => useMemoryFilters(owner)).result;

const getGroup = (groups: FilterGroupI[], label: string) => groups.find((group) => group.label === label);

const getOptionLabels = (groups: FilterGroupI[], label: string) =>
    getGroup(groups, label)?.options.map((option) => option.label);

beforeEach(() => {
    mocks.isAdmin = false;

    mocks.agentsQuery.mockReturnValue({
        data: {
            aiAgents: [
                {name: 'support', projectWorkflowUuid: 'support-uuid', title: 'Support'},
                {name: 'sales', projectWorkflowUuid: 'sales-uuid', title: 'Sales agent'},
                {name: 'idle', projectWorkflowUuid: 'idle-uuid', title: 'Idle'},
            ],
        },
        isError: false,
    });
    mocks.memoriesQuery.mockReturnValue({data: [SALES_MEMORY, SUPPORT_MEMORY, UNKNOWN_AGENT_MEMORY], isError: false});
    mocks.principalsQuery.mockReturnValue({data: PRINCIPALS, isError: false});
});

describe('useMemoryFilters', () => {
    it('offers only the agents that created a memory, and an option for the rest', () => {
        const result = render('deployments');

        expect(getOptionLabels(result.current.filterGroups, 'Agent')).toEqual([
            'All',
            'Sales agent',
            'Support',
            'No agent',
        ]);
    });

    it('narrows the memories to the selected agent', () => {
        const result = render('deployments');

        act(() => getGroup(result.current.filterGroups, 'Agent')!.onChange('sales-uuid'));

        expect(result.current.memories).toEqual([SALES_MEMORY]);

        act(() => getGroup(result.current.filterGroups, 'Agent')!.onChange('NO_AGENT'));

        expect(result.current.memories).toEqual([UNKNOWN_AGENT_MEMORY]);
    });

    it('keeps every memory and reports the failure when the agents cannot be loaded', () => {
        mocks.agentsQuery.mockReturnValue({data: undefined, isError: true});

        const result = render('deployments');

        expect(getGroup(result.current.filterGroups, 'Agent')).toBeUndefined();
        expect(result.current.memories).toHaveLength(3);
        expect(result.current.filterLoadError?.message).toMatch(/could not load agents/i);
    });

    it('offers no filter and no user column for the AI Hub memories of a regular user', () => {
        mocks.memoriesQuery.mockReturnValue({data: [OWN_MEMORY], isError: false});

        const result = render('user');

        expect(result.current.filterGroups).toEqual([]);
        expect(result.current.showUsers).toBe(false);
        expect(result.current.isEditable(OWN_MEMORY)).toBe(true);
        expect(result.current.isDeletable(OWN_MEMORY)).toBe(true);
    });

    it('lets an admin filter AI Hub memories by user, and delete but not edit those of others', () => {
        mocks.isAdmin = true;
        mocks.memoriesQuery.mockReturnValue({data: [OWN_MEMORY, OTHER_USER_MEMORY], isError: false});

        const result = render('user');

        expect(getOptionLabels(result.current.filterGroups, 'User')).toEqual(['All', 'My memories', 'Ana']);
        expect(result.current.showUsers).toBe(true);
        expect(result.current.getUserLabel(OTHER_USER_MEMORY)).toBe('Ana');
        expect(result.current.getUserLabel(OWN_MEMORY)).toBe('You');
        expect(result.current.isEditable(OWN_MEMORY)).toBe(true);
        expect(result.current.isEditable(OTHER_USER_MEMORY)).toBe(false);
        expect(result.current.isDeletable(OTHER_USER_MEMORY)).toBe(true);

        act(() => getGroup(result.current.filterGroups, 'User')!.onChange('USER:43'));

        expect(mocks.memoriesQuery).toHaveBeenLastCalledWith(7, 0, 'USER', 43);
    });

    it('lets an admin edit their own memories when the owners cannot be loaded', () => {
        mocks.isAdmin = true;
        mocks.memoriesQuery.mockReturnValue({data: [OWN_MEMORY, OTHER_USER_MEMORY], isError: false});
        mocks.principalsQuery.mockReturnValue({data: undefined, isError: true});

        const result = render('user');

        expect(result.current.isEditable(OWN_MEMORY)).toBe(true);
        expect(result.current.getUserLabel(OWN_MEMORY)).toBe('You');
        expect(result.current.isEditable(OTHER_USER_MEMORY)).toBe(false);
        expect(result.current.filterLoadError?.message).toMatch(/user names and the User filter/);
    });

    it('keeps the selected agent when its last memory is gone', () => {
        const {rerender, result} = renderHook(() => useMemoryFilters('deployments'));

        act(() => getGroup(result.current.filterGroups, 'Agent')!.onChange('sales-uuid'));

        mocks.memoriesQuery.mockReturnValue({data: [SUPPORT_MEMORY], isError: false});

        rerender();

        expect(getGroup(result.current.filterGroups, 'Agent')?.value).toBe('sales-uuid');
        expect(result.current.memories).toEqual([]);
    });

    it('shows every memory again once the selected agent is deleted', () => {
        const {rerender, result} = renderHook(() => useMemoryFilters('deployments'));

        act(() => getGroup(result.current.filterGroups, 'Agent')!.onChange('sales-uuid'));

        mocks.agentsQuery.mockReturnValue({
            data: {aiAgents: [{name: 'support', projectWorkflowUuid: 'support-uuid', title: 'Support'}]},
            isError: false,
        });

        rerender();

        expect(getGroup(result.current.filterGroups, 'Agent')?.value).toBe('ALL');
        expect(result.current.memories).toHaveLength(3);
    });

    it('tells an admin who sees every memory that user names are missing too', () => {
        mocks.isAdmin = true;
        mocks.principalsQuery.mockReturnValue({data: undefined, isError: true});

        expect(render('all').current.filterLoadError?.message).toMatch(
            /user names and the User and Project Deployment filters/
        );
    });

    it('reports every filter that is missing and retries all of them', () => {
        const refetchAgents = vi.fn();
        const refetchPrincipals = vi.fn();

        mocks.agentsQuery.mockReturnValue({data: undefined, isError: true, refetch: refetchAgents});
        mocks.principalsQuery.mockReturnValue({data: undefined, isError: true, refetch: refetchPrincipals});

        const result = render('deployments');

        expect(result.current.filterLoadError?.message).toMatch(/Project Deployment filter.*Agent filter/);

        result.current.filterLoadError?.onRetry();

        expect(refetchAgents).toHaveBeenCalled();
        expect(refetchPrincipals).toHaveBeenCalled();
    });

    it('reports nothing when only a background reload fails', () => {
        const agents = mocks.agentsQuery();

        mocks.agentsQuery.mockReturnValue({...agents, isError: true});
        mocks.principalsQuery.mockReturnValue({data: PRINCIPALS, isError: true});

        const result = render('deployments');

        expect(result.current.filterLoadError).toBeUndefined();
        expect(getGroup(result.current.filterGroups, 'Agent')).toBeDefined();
    });

    it('keeps users and deployments in separate filters for an admin who sees every memory', () => {
        mocks.isAdmin = true;
        mocks.memoriesQuery.mockReturnValue({data: [OWN_MEMORY, OTHER_USER_MEMORY, SALES_MEMORY], isError: false});

        const result = render('all');

        expect(getOptionLabels(result.current.filterGroups, 'User')).toEqual(['All', 'My memories', 'Ana']);
        expect(getOptionLabels(result.current.filterGroups, 'Project Deployment')).toEqual(['All', 'Sales']);
        expect(result.current.showUsers).toBe(true);

        act(() => getGroup(result.current.filterGroups, 'User')!.onChange('USER:43'));

        expect(getGroup(result.current.filterGroups, 'User')?.value).toBe('USER:43');
        expect(getGroup(result.current.filterGroups, 'Project Deployment')?.value).toBe('ALL');

        act(() => getGroup(result.current.filterGroups, 'Project Deployment')!.onChange('ALL'));

        expect(getGroup(result.current.filterGroups, 'User')?.value).toBe('USER:43');

        act(() => getGroup(result.current.filterGroups, 'User')!.onChange('ALL'));

        expect(getGroup(result.current.filterGroups, 'User')?.value).toBe('ALL');
    });

    it('allows only an admin to change the memories of a deployment', () => {
        expect(render('deployments').current.isEditable(SALES_MEMORY)).toBe(false);
        expect(render('deployments').current.isDeletable(SALES_MEMORY)).toBe(false);

        mocks.isAdmin = true;

        expect(render('deployments').current.isEditable(SALES_MEMORY)).toBe(true);
        expect(render('deployments').current.isDeletable(SALES_MEMORY)).toBe(true);
    });
});
