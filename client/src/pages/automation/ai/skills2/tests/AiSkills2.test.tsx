import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {useCopilotStore} from '@/shared/components/copilot/stores/useCopilotStore';
import {AiSkill} from '@/shared/middleware/graphql';
import {applicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {render, screen, userEvent, windowResizeObserver} from '@/shared/util/test-utils';
import {MemoryRouter, Route, Routes} from 'react-router-dom';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import AiSkills2 from '../AiSkills2';

const hoisted = vi.hoisted(() => ({
    handleBackMock: vi.fn(),
    panelState: {isError: false, isLoading: false, skills: [] as AiSkill[]},
}));

vi.mock('@/pages/automation/ai/skills/hooks/useAiSkills', () => ({
    default: () => ({handleBack: hoisted.handleBackMock}),
}));

vi.mock('@/pages/automation/ai/skills/hooks/useAiSkillsPanel', () => ({
    default: () => hoisted.panelState,
}));

vi.mock('@/pages/automation/ai/skills/hooks/useAiSkillsList', () => ({
    default: () => ({deleteSkill: vi.fn(), handleDownloadSkill: vi.fn(), updateSkill: vi.fn()}),
}));

vi.mock('@/pages/automation/ai/skills/hooks/useAiSkillsTagFilterGroups', () => ({
    default: () => [],
}));

vi.mock('@/pages/automation/ai/skills/components/AiSkillListItemTagList', () => ({
    default: () => <div />,
}));

vi.mock('@/pages/automation/ai/skills/components/AiSkillsCreateDropdown', () => ({
    default: () => <button type="button">Create Skill</button>,
}));

vi.mock('@/pages/automation/ai/skills/components/AiSkillsEmptyState', () => ({
    default: () => <div data-testid="skills-empty-state" />,
}));

vi.mock('@/pages/automation/ai/skills/components/AiSkillComposer', () => ({
    default: () => <div data-testid="skill-composer" />,
}));

const SKILLS: AiSkill[] = [
    {description: 'Formats meeting notes', id: '1', lastModifiedDate: '2026-12-01T10:00:00Z', name: 'meeting-notes'},
    {description: 'Writes release notes', id: '2', lastModifiedDate: '2026-12-10T10:00:00Z', name: 'changelog'},
] as AiSkill[];

const renderAt = (pathname: string) =>
    render(
        <TooltipProvider>
            <MemoryRouter initialEntries={[pathname]}>
                <Routes>
                    <Route element={<AiSkills2 />} path="/settings/ai/skills2" />

                    <Route element={<AiSkills2 />} path="/settings/ai/skills2/new" />

                    <Route element={<div data-testid="old-skills" />} path="/settings/ai/skills" />
                </Routes>
            </MemoryRouter>
        </TooltipProvider>
    );

const getSkillNames = () =>
    screen
        .getAllByRole('listitem')
        .map((listItem) => listItem.querySelector('button')?.textContent)
        .filter(Boolean);

describe('AiSkills2', () => {
    beforeEach(() => {
        windowResizeObserver();

        hoisted.panelState = {isError: false, isLoading: false, skills: SKILLS};

        applicationInfoStore.setState((state) => ({...state, ai: {...state.ai, copilot: {enabled: true}}}));
    });

    it('lists the skills sorted by name with a count in the title', () => {
        renderAt('/settings/ai/skills2');

        expect(screen.getByLabelText('2 skills')).toBeInTheDocument();
        expect(getSkillNames()).toEqual(['changelog', 'meeting-notes']);
    });

    it('filters the skills by name or description', async () => {
        renderAt('/settings/ai/skills2');

        await userEvent.type(screen.getByRole('searchbox', {name: 'Search skills'}), 'meeting');

        expect(getSkillNames()).toEqual(['meeting-notes']);
    });

    it('sorts the skills by the modified column', async () => {
        renderAt('/settings/ai/skills2');

        await userEvent.click(screen.getByRole('button', {name: /^Modified:/}));

        expect(getSkillNames()).toEqual(['changelog', 'meeting-notes']);

        await userEvent.click(screen.getByRole('button', {name: /^Modified:/}));

        expect(getSkillNames()).toEqual(['meeting-notes', 'changelog']);
    });

    it('shows the empty state when there are no skills', () => {
        hoisted.panelState = {isError: false, isLoading: false, skills: []};

        renderAt('/settings/ai/skills2');

        expect(screen.getByTestId('skills-empty-state')).toBeInTheDocument();
    });

    it('shows the composer with a way back on the new route', async () => {
        renderAt('/settings/ai/skills2/new');

        expect(screen.getByRole('heading', {name: 'Create Skill With AI'})).toBeInTheDocument();
        expect(screen.getByTestId('skill-composer')).toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: 'Back to skills'}));

        expect(hoisted.handleBackMock).toHaveBeenCalled();
    });

    it('starts a new composer conversation from the page header', async () => {
        useCopilotStore.setState({conversationId: 'first-conversation', messages: [{content: 'draft', role: 'user'}]});

        renderAt('/settings/ai/skills2/new');

        await userEvent.click(screen.getByRole('button', {name: 'Clean messages'}));

        expect(useCopilotStore.getState().messages).toEqual([]);
        expect(useCopilotStore.getState().conversationId).not.toBe('first-conversation');
    });

    it('sends the composer back to the list when Copilot is off', () => {
        applicationInfoStore.setState((state) => ({...state, ai: {...state.ai, copilot: {enabled: false}}}));

        renderAt('/settings/ai/skills2/new');

        expect(screen.getByTestId('old-skills')).toBeInTheDocument();
    });
});
