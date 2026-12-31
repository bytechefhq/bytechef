import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import useCopilotPostTurnRegistry from '@/shared/components/copilot/stores/useCopilotPostTurnRegistry';
import {Source} from '@/shared/components/copilot/stores/useCopilotStore';
import {applicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {render, resetAll, screen, userEvent, windowResizeObserver} from '@/shared/util/test-utils';
import {MemoryRouter, Route, Routes} from 'react-router-dom';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import AiSkills from '../AiSkills';
import useAiSkillDetailToolbarStore from '../stores/useAiSkillDetailToolbarStore';
import {useAiSkillsStore} from '../stores/useAiSkillsStore';

const {closeSkillDetailMock, invalidateSkillQueriesMock, navigateMock, openSkillDetailMock, tagFilterGroupsRef} =
    vi.hoisted(() => ({
        closeSkillDetailMock: vi.fn(),
        invalidateSkillQueriesMock: vi.fn(),
        navigateMock: vi.fn(),
        openSkillDetailMock: vi.fn(),
        tagFilterGroupsRef: {current: [] as unknown[]},
    }));

vi.mock('@/pages/automation/ai/skills/AiSkillsPanel', () => ({
    default: () => <div data-testid="skills-panel" />,
}));

vi.mock('@/pages/automation/ai/skills/components/AiSkillComposer', () => ({
    default: () => <div data-testid="skill-composer" />,
}));

vi.mock('@/pages/automation/ai/skills/components/AiSkillsCreateDropdown', () => ({
    default: () => <button type="button">Create Skill</button>,
}));

vi.mock('@/pages/automation/ai/skills/hooks/useAiSkillsTagFilterGroups', () => ({
    default: () => tagFilterGroupsRef.current,
}));

vi.mock('@/pages/automation/ai/skills/utils/invalidateSkillQueries', () => ({
    default: invalidateSkillQueriesMock,
}));

vi.mock('react-router-dom', async (importOriginal) => ({
    ...(await importOriginal<typeof import('react-router-dom')>()),
    useNavigate: () => navigateMock,
}));

const LIST_PATH = '/settings/ai/skills';

const renderPage = (pathname = LIST_PATH) =>
    render(
        <TooltipProvider>
            <MemoryRouter initialEntries={[pathname]}>
                <Routes>
                    <Route element={<AiSkills />} path="/settings/ai/skills/new" />

                    <Route element={<AiSkills />} path="/settings/ai/skills/:skillId" />

                    <Route element={<AiSkills />} path="/settings/ai/skills" />
                </Routes>
            </MemoryRouter>
        </TooltipProvider>
    );

describe('AiSkills', () => {
    beforeEach(() => {
        windowResizeObserver();

        useAiSkillDetailToolbarStore.getState().resetToolbar();

        useAiSkillsStore.setState({
            closeSkillDetail: closeSkillDetailMock,
            openSkillDetail: openSkillDetailMock,
            searchQuery: '',
            selectedSkillId: null,
            skillsHeaderInfo: {},
            skillsView: 'list',
        });

        tagFilterGroupsRef.current = [];
    });

    afterEach(() => {
        resetAll();

        applicationInfoStore.setState((state) => ({...state, featureFlags: {}}));
    });

    it('renders the list toolbar with the search box and the create control', () => {
        renderPage();

        expect(screen.getByText('AI Skills')).toBeInTheDocument();
        expect(screen.getByPlaceholderText('Search skills...')).toBeInTheDocument();
        expect(screen.getByText('Create Skill')).toBeInTheDocument();
    });

    it('hides the search box and the create control while the list is empty', () => {
        useAiSkillsStore.setState({skillsView: 'empty'});

        renderPage();

        expect(screen.queryByPlaceholderText('Search skills...')).not.toBeInTheDocument();
        expect(screen.queryByText('Create Skill')).not.toBeInTheDocument();
    });

    it('opens the skill the route points at', () => {
        renderPage(`${LIST_PATH}/42`);

        expect(openSkillDetailMock).toHaveBeenCalledWith('42', '');
    });

    it('closes an open detail when the route returns to the list', () => {
        useAiSkillsStore.setState({selectedSkillId: '42', skillsView: 'detail'});

        renderPage();

        expect(closeSkillDetailMock).toHaveBeenCalled();
    });

    it('titles the detail route with the skill name and falls back to Skill', () => {
        useAiSkillsStore.setState({selectedSkillId: '42', skillsHeaderInfo: {title: 'billing-runbook'}});

        const {unmount} = renderPage(`${LIST_PATH}/42`);

        expect(screen.getByText('billing-runbook')).toBeInTheDocument();

        unmount();

        useAiSkillsStore.setState({skillsHeaderInfo: {}});

        renderPage(`${LIST_PATH}/42`);

        expect(screen.getByText('Skill')).toBeInTheDocument();
    });

    it('sends the back control to the Organization skills list', () => {
        renderPage('/settings/ai/skills/42');

        screen.getByLabelText('Back to skills').click();

        expect(navigateMock).toHaveBeenCalledWith('/settings/ai/skills');
    });

    describe('composer route', () => {
        const enableCopilot = (enabled: boolean) =>
            applicationInfoStore.setState((state) => ({...state, ai: {...state.ai, copilot: {enabled}}}));

        afterEach(() => enableCopilot(false));

        it('renders the Create With AI composer in place of the skills panel', () => {
            enableCopilot(true);

            renderPage(`${LIST_PATH}/new`);

            expect(screen.getByTestId('skill-composer')).toBeInTheDocument();
            expect(screen.queryByTestId('skills-panel')).not.toBeInTheDocument();
            expect(screen.getByText('Create Skill With AI')).toBeInTheDocument();
            expect(screen.queryByPlaceholderText('Search skills...')).not.toBeInTheDocument();
            expect(openSkillDetailMock).not.toHaveBeenCalled();
        });

        it('sends the back control from the composer to the skills list', () => {
            enableCopilot(true);

            renderPage(`${LIST_PATH}/new`);

            screen.getByLabelText('Back to skills').click();

            expect(navigateMock).toHaveBeenCalledWith(LIST_PATH);
        });

        it('returns to the skills list when Copilot is disabled', () => {
            enableCopilot(false);

            renderPage(`${LIST_PATH}/new`);

            expect(screen.queryByTestId('skill-composer')).not.toBeInTheDocument();
            expect(screen.getByTestId('skills-panel')).toBeInTheDocument();
        });
    });

    it('refreshes the skill queries after a copilot turn', () => {
        renderPage();

        expect(invalidateSkillQueriesMock).not.toHaveBeenCalled();

        useCopilotPostTurnRegistry.getState().runFor(Source.SKILLS);

        expect(invalidateSkillQueriesMock).toHaveBeenCalled();
    });

    describe('detail more-actions menu', () => {
        const onCopilot = vi.fn();
        const onDelete = vi.fn();
        const onDownload = vi.fn();
        const onSave = vi.fn();

        const openMoreActionsMenu = async (canManage = true) => {
            useAiSkillDetailToolbarStore.setState({canManage, handlers: {onCopilot, onDelete, onDownload, onSave}});
            useAiSkillsStore.setState({selectedSkillId: '42', skillsView: 'detail'});

            renderPage(`${LIST_PATH}/42`);

            await userEvent.click(screen.getByRole('button', {name: 'More actions'}));
        };

        it('renders with the design-system DropdownMenu', async () => {
            await openMoreActionsMenu();

            expect(screen.getByRole('menu')).toHaveClass('bg-surface-neutral-primary');
            expect(screen.getByRole('menuitem', {name: 'Download Skill'})).toBeInTheDocument();
            expect(screen.getByRole('menuitem', {name: 'Delete Skill'})).toHaveClass(
                'text-content-destructive-primary'
            );
        });

        it('downloads the skill when Download Skill is clicked', async () => {
            await openMoreActionsMenu();

            await userEvent.click(screen.getByRole('menuitem', {name: 'Download Skill'}));

            expect(onDownload).toHaveBeenCalledTimes(1);
        });

        it('deletes the skill when Delete Skill is clicked', async () => {
            await openMoreActionsMenu();

            await userEvent.click(screen.getByRole('menuitem', {name: 'Delete Skill'}));

            expect(onDelete).toHaveBeenCalledTimes(1);
        });

        it('offers only Download Skill and no Save to a member who may not manage the skill', async () => {
            await openMoreActionsMenu(false);

            expect(screen.getByRole('menuitem', {name: 'Download Skill'})).toBeInTheDocument();
            expect(screen.queryByRole('menuitem', {name: 'Delete Skill'})).not.toBeInTheDocument();
            expect(screen.queryByRole('button', {name: 'Save changes'})).not.toBeInTheDocument();
        });
    });
});
