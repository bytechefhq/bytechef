import {QueryClient, QueryClientProvider} from '@tanstack/react-query';
import {render, screen} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {ReactNode} from 'react';
import {beforeAll, beforeEach, describe, expect, it, vi} from 'vitest';

import AgentSkillsCard from '../AgentSkillsCard';

beforeAll(() => {
    Element.prototype.hasPointerCapture = vi.fn(() => false);
    Element.prototype.setPointerCapture = vi.fn();
    Element.prototype.releasePointerCapture = vi.fn();
    Element.prototype.scrollIntoView = vi.fn();
});

const {addAgentElementMutate, deleteAgentElementMutate, updateAgentElementMutate} = vi.hoisted(() => ({
    addAgentElementMutate: vi.fn(),
    deleteAgentElementMutate: vi.fn(),
    updateAgentElementMutate: vi.fn(),
}));

vi.mock('@/shared/middleware/graphql', () => ({
    useAddAiAgentElementMutation: () => ({isPending: false, mutate: addAgentElementMutate}),
    useAiSkillVersionsQuery: vi.fn(),
    useAiSkillsQuery: vi.fn(),
    useDeleteAiAgentElementMutation: () => ({isPending: false, mutate: deleteAgentElementMutate}),
    useUpdateAiAgentElementMutation: () => ({isPending: false, mutate: updateAgentElementMutate}),
}));

const {useAiSkillVersionsQuery, useAiSkillsQuery} = await import('@/shared/middleware/graphql');

const mockUseAiSkillVersionsQuery = vi.mocked(useAiSkillVersionsQuery);
const mockUseAiSkillsQuery = vi.mocked(useAiSkillsQuery);

const SKILL = {
    createdDate: '',
    description: null,
    id: 'skill-1',
    lastModifiedDate: '',
    name: 'Refunds',
    tags: [],
};

const SKILL_ELEMENT = {
    connectionId: null,
    id: 'element-1',
    kind: 'SKILL',
    parameters: {},
    position: 0,
    referenceId: 'skill-1',
};

const wrap = (ui: ReactNode) => {
    const queryClient = new QueryClient({defaultOptions: {mutations: {retry: false}, queries: {retry: false}}});

    return render(<QueryClientProvider client={queryClient}>{ui}</QueryClientProvider>);
};

beforeEach(() => {
    addAgentElementMutate.mockReset();
    deleteAgentElementMutate.mockReset();
    updateAgentElementMutate.mockReset();
    mockUseAiSkillVersionsQuery.mockReset().mockReturnValue({
        data: {aiSkillVersions: [{version: 3}, {version: 2}, {version: 1}]},
        // eslint-disable-next-line @typescript-eslint/no-explicit-any
    } as any);
    // eslint-disable-next-line @typescript-eslint/no-explicit-any
    mockUseAiSkillsQuery.mockReset().mockReturnValue({data: {aiSkills: [SKILL]}} as any);
});

describe('AgentSkillsCard', () => {
    it('fires the add-element mutation with kind SKILL and the skill id as referenceId', async () => {
        wrap(<AgentSkillsCard agentId="agent-1" elements={[]} />);

        await userEvent.click(screen.getByRole('button', {name: 'Add skill'}));
        await userEvent.click(screen.getByLabelText('Skill'));
        await userEvent.click(await screen.findByRole('option', {name: 'Refunds'}));
        await userEvent.click(screen.getByRole('button', {name: 'Add'}));

        expect(addAgentElementMutate).toHaveBeenCalledWith({
            input: {agentId: 'agent-1', kind: 'SKILL', referenceId: 'skill-1'},
        });
    });

    it('fires the delete-element mutation when an attached skill is deleted', async () => {
        // eslint-disable-next-line @typescript-eslint/no-explicit-any
        wrap(<AgentSkillsCard agentId="agent-1" elements={[SKILL_ELEMENT] as any} />);

        await userEvent.click(screen.getByRole('button', {name: 'Delete Refunds'}));

        expect(deleteAgentElementMutate).toHaveBeenCalledWith({id: 'element-1'});
    });

    it('offers no skills to add once every skill is already attached', async () => {
        // eslint-disable-next-line @typescript-eslint/no-explicit-any
        wrap(<AgentSkillsCard agentId="agent-1" elements={[SKILL_ELEMENT] as any} />);

        await userEvent.click(screen.getByRole('button', {name: 'Add skill'}));

        expect(screen.getByText('No skills left to add')).toBeInTheDocument();
    });

    it('says that no skill exists yet instead of offering none', async () => {
        // eslint-disable-next-line @typescript-eslint/no-explicit-any
        mockUseAiSkillsQuery.mockReturnValue({data: {aiSkills: []}} as any);

        wrap(<AgentSkillsCard agentId="agent-1" elements={[]} />);

        await userEvent.click(screen.getByRole('button', {name: 'Add skill'}));

        expect(screen.getByText('No skills created yet')).toBeInTheDocument();
    });

    it('shows the empty state when the agent has no skills attached', () => {
        wrap(<AgentSkillsCard agentId="agent-1" elements={[]} />);

        expect(screen.getByText('No skills added yet.')).toBeInTheDocument();
    });

    it('uses the latest version by default and offers the versions of the skill', async () => {
        // eslint-disable-next-line @typescript-eslint/no-explicit-any
        wrap(<AgentSkillsCard agentId="agent-1" elements={[SKILL_ELEMENT] as any} />);

        const versionSelect = screen.getByLabelText('Version of Refunds');

        expect(versionSelect).toHaveTextContent('Latest');

        await userEvent.click(versionSelect);

        const options = await screen.findAllByRole('option');

        expect(options.map((option) => option.textContent)).toEqual(['Latest', 'V3', 'V2', 'V1']);
    });

    it('saves the chosen version in the parameters of the element', async () => {
        // eslint-disable-next-line @typescript-eslint/no-explicit-any
        wrap(<AgentSkillsCard agentId="agent-1" elements={[SKILL_ELEMENT] as any} />);

        await userEvent.click(screen.getByLabelText('Version of Refunds'));
        await userEvent.click(await screen.findByRole('option', {name: 'V3'}));

        expect(updateAgentElementMutate).toHaveBeenCalledWith({input: {id: 'element-1', parameters: {version: 3}}});
    });

    it('removes the version when the latest one is chosen again', async () => {
        // eslint-disable-next-line @typescript-eslint/no-explicit-any
        wrap(<AgentSkillsCard agentId="agent-1" elements={[{...SKILL_ELEMENT, parameters: {version: 2}}] as any} />);

        const versionSelect = screen.getByLabelText('Version of Refunds');

        expect(versionSelect).toHaveTextContent('V2');

        await userEvent.click(versionSelect);
        await userEvent.click(await screen.findByRole('option', {name: 'Latest'}));

        expect(updateAgentElementMutate).toHaveBeenCalledWith({input: {id: 'element-1', parameters: {}}});
    });

    it('selects a version that was saved as text', () => {
        // eslint-disable-next-line @typescript-eslint/no-explicit-any
        wrap(<AgentSkillsCard agentId="agent-1" elements={[{...SKILL_ELEMENT, parameters: {version: '2'}}] as any} />);

        expect(screen.getByLabelText('Version of Refunds')).toHaveTextContent(/^V2$/);
    });

    it('says that a chosen version was deleted', () => {
        // eslint-disable-next-line @typescript-eslint/no-explicit-any
        wrap(<AgentSkillsCard agentId="agent-1" elements={[{...SKILL_ELEMENT, parameters: {version: 9}}] as any} />);

        expect(screen.getByLabelText('Version of Refunds')).toHaveTextContent('V9 (deleted)');
    });

    it('says that a skill is unavailable, keeps its version and lets it be removed', async () => {
        // eslint-disable-next-line @typescript-eslint/no-explicit-any
        mockUseAiSkillsQuery.mockReturnValue({data: {aiSkills: []}} as any);

        // eslint-disable-next-line @typescript-eslint/no-explicit-any
        wrap(<AgentSkillsCard agentId="agent-1" elements={[{...SKILL_ELEMENT, parameters: {version: 2}}] as any} />);

        expect(screen.getByText('Skill unavailable: deleted, or you have no access to it')).toBeInTheDocument();
        expect(screen.getByText('V2')).toBeInTheDocument();
        expect(screen.queryByLabelText(/^Version of/)).not.toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: 'Delete skill'}));

        expect(deleteAgentElementMutate).toHaveBeenCalledWith({id: 'element-1'});
    });
});
