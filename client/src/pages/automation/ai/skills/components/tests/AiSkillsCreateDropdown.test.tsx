import useCopilotPanelStore from '@/shared/components/copilot/stores/useCopilotPanelStore';
import {MODE, Source, useCopilotStore} from '@/shared/components/copilot/stores/useCopilotStore';
import {applicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {render, resetAll, screen} from '@/shared/util/test-utils';
import {MemoryRouter} from 'react-router-dom';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import AiSkillsCreateDropdown from '../AiSkillsCreateDropdown';

vi.mock('@/pages/automation/ai/skills/components/AiSkillCreateWithAiDialog', () => ({
    default: ({onCreated}: {onCreated: (id: string, prompt: string) => void}) => (
        <button
            data-testid="create-with-ai-created"
            onClick={() => onCreated('42', 'Summarize support tickets')}
            type="button"
        />
    ),
}));

vi.mock('@/pages/automation/ai/skills/components/AiSkillUploadDialog', () => ({
    default: ({onCreated}: {onCreated: (id: string | null) => void}) => (
        <button data-testid="upload-created" onClick={() => onCreated('99')} type="button" />
    ),
}));

vi.mock('@/pages/automation/ai/skills/components/AiSkillWriteDialog', () => ({
    default: ({onCreated}: {onCreated: (id: string | null) => void}) => (
        <button data-testid="write-created" onClick={() => onCreated(null)} type="button" />
    ),
}));

vi.mock('react-router-dom', async (importOriginal) => ({
    ...(await importOriginal<typeof import('react-router-dom')>()),
    useNavigate: () => navigateMock,
}));

vi.mock('@/components/DropdownMenu/DropdownMenu', () => ({
    DropdownMenu: ({children}: {children: React.ReactNode}) => <div data-testid="dropdown-menu">{children}</div>,
    DropdownMenuContent: ({children}: {children: React.ReactNode}) => (
        <div data-testid="dropdown-content">{children}</div>
    ),
    DropdownMenuItem: ({
        children,
        icon,
        label,
        onClick,
    }: {
        children?: React.ReactNode;
        icon?: React.ReactNode;
        label?: string;
        onClick?: () => void;
    }) => (
        <button data-testid="dropdown-item" onClick={onClick}>
            {icon}

            {label ?? children}
        </button>
    ),
    DropdownMenuTrigger: ({children}: {asChild?: boolean; children: React.ReactNode}) => (
        <div data-testid="dropdown-trigger">{children}</div>
    ),
}));

const {navigateMock} = vi.hoisted(() => ({navigateMock: vi.fn()}));

const renderComponent = (pathname = '/settings/ai/skills', trigger?: React.ReactNode) =>
    render(
        <MemoryRouter initialEntries={[pathname]}>
            <AiSkillsCreateDropdown trigger={trigger} />
        </MemoryRouter>
    );

describe('AiSkillsCreateDropdown', () => {
    beforeEach(() => {
        applicationInfoStore.setState((state) => ({
            ...state,
            ai: {...state.ai, copilot: {enabled: false}},
        }));
    });

    afterEach(() => {
        resetAll();

        applicationInfoStore.setState((state) => ({
            ...state,
            ai: {...state.ai, copilot: {enabled: false}},
        }));
    });

    it('does not render the Create With AI item when copilot is disabled', () => {
        renderComponent();

        expect(screen.queryByText('Create With AI')).not.toBeInTheDocument();
    });

    it('renders the Create With AI item when copilot is enabled', () => {
        applicationInfoStore.setState((state) => ({
            ...state,
            ai: {...state.ai, copilot: {enabled: true}},
        }));

        renderComponent();

        expect(screen.getByText('Create With AI')).toBeInTheDocument();
    });

    it('opens the newly created skill on the mount the dropdown was used from', () => {
        renderComponent();

        screen.getByTestId('upload-created').click();

        expect(navigateMock).toHaveBeenCalledWith('/settings/ai/skills/99');
    });

    it('opens the created skill under Organization settings from outside the settings pages', () => {
        renderComponent('/automation/projects/7');

        screen.getByTestId('upload-created').click();

        expect(navigateMock).toHaveBeenCalledWith('/settings/ai/skills/99');
    });

    it('stays put when the dialog reports no created skill', () => {
        renderComponent();

        screen.getByTestId('write-created').click();

        expect(navigateMock).not.toHaveBeenCalled();
    });

    it('opens the skill created with AI and hands its prompt to Copilot', () => {
        useCopilotStore.setState({messages: [{content: 'old', role: 'user'}]});

        renderComponent();

        screen.getByTestId('create-with-ai-created').click();

        const {context, messages, pendingPrompt} = useCopilotStore.getState();

        expect(navigateMock).toHaveBeenCalledWith('/settings/ai/skills/42');
        expect(context).toEqual({
            mode: MODE.BUILD,
            parameters: {intent: 'create_skill', skillId: '42'},
            source: Source.SKILLS,
        });
        expect(messages).toEqual([]);
        expect(pendingPrompt).toBe('Summarize support tickets');
        expect(useCopilotPanelStore.getState().copilotPanelOpen).toBe(true);

        useCopilotStore.setState({pendingPrompt: undefined});
        useCopilotPanelStore.getState().setCopilotPanelOpen(false);
    });

    it('renders a caller-supplied trigger instead of the default button', () => {
        renderComponent('/settings/ai/skills', <button type="button">Add</button>);

        expect(screen.getByText('Add')).toBeInTheDocument();
        expect(screen.queryByText('Create Skill')).not.toBeInTheDocument();
    });
});
