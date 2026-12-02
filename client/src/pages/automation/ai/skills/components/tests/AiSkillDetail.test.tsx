import {FileTreeNodeI} from '@/pages/automation/ai/skills/hooks/useAiSkillDetail';
import useAiSkillDetailToolbarStore from '@/pages/automation/ai/skills/stores/useAiSkillDetailToolbarStore';
import {useAiSkillsStore} from '@/pages/automation/ai/skills/stores/useAiSkillsStore';
import useCopilotPanelStore from '@/shared/components/copilot/stores/useCopilotPanelStore';
import {MODE, Source, useCopilotStore} from '@/shared/components/copilot/stores/useCopilotStore';
import * as graphql from '@/shared/middleware/graphql';
import {act, render, screen, waitFor} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {StrictMode} from 'react';
import {MemoryRouter, Route, Routes} from 'react-router-dom';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import AiSkillDetail from '../AiSkillDetail';

const {canManageMock} = vi.hoisted(() => ({canManageMock: vi.fn(() => true)}));

vi.mock('@/pages/automation/ai/skills/hooks/useCanManageAiSkill', () => ({
    default: () => canManageMock(),
}));

const handleAddFile = vi.fn();
const handleDelete = vi.fn();
const handleRemoveFile = vi.fn();

const aiSkillDetailHookMock = vi.fn(() => ({
    editorLanguage: 'plaintext',
    fileContent: '',
    filePaths: [] as string[],
    fileTree: [] as FileTreeNodeI[],
    handleAddFile,
    handleDelete,
    handleDownload: vi.fn(),
    handleFileSelect: vi.fn(),
    handleRemoveFile,
    handleSaveContent: vi.fn(),
    isFileContentLoading: false,
    isMarkdown: false,
    isSaving: false,
    selectedFilePath: null,
    skill: undefined as {id: string; name: string} | undefined,
}));

const mockLoadedSkill = () => {
    const defaultHookResult = aiSkillDetailHookMock();

    aiSkillDetailHookMock.mockReturnValue({
        ...defaultHookResult,
        filePaths: ['notes.txt'],
        fileTree: [{children: [], name: 'notes.txt', path: 'notes.txt', type: 'file'}],
        skill: {id: '7', name: 'Test skill'},
    });
};

vi.mock('@/pages/automation/ai/skills/hooks/useAiSkillDetail', async () => {
    const actual = await vi.importActual<typeof import('@/pages/automation/ai/skills/hooks/useAiSkillDetail')>(
        '@/pages/automation/ai/skills/hooks/useAiSkillDetail'
    );

    return {
        ...actual,
        default: () => aiSkillDetailHookMock(),
    };
});

vi.mock('@/shared/middleware/graphql', async () => {
    const actual = await vi.importActual<typeof import('@/shared/middleware/graphql')>('@/shared/middleware/graphql');

    return {
        ...actual,
        useAiSkillFileContentQuery: vi.fn(() => ({data: undefined, isLoading: false})),
        useAiSkillFilePathsQuery: vi.fn(() => ({data: {aiSkillFilePaths: []}})),
        useAiSkillQuery: vi.fn(() => ({data: {aiSkill: {description: null, id: '7', name: 'Test skill'}}})),
    };
});

describe('AiSkillDetail', () => {
    beforeEach(() => {
        useCopilotPanelStore.setState({copilotPanelOpen: false});
        vi.clearAllMocks();
        aiSkillDetailHookMock.mockReset();
        canManageMock.mockReturnValue(true);
    });

    it('closes the copilot panel when the detail view unmounts', async () => {
        const {unmount} = render(<AiSkillDetail />);

        useCopilotPanelStore.getState().setCopilotPanelOpen(true);

        unmount();

        await waitFor(() => {
            expect(useCopilotPanelStore.getState().copilotPanelOpen).toBe(false);
        });
    });

    it('keeps the copilot panel open through the StrictMode effect remount', () => {
        vi.useFakeTimers();

        try {
            useCopilotPanelStore.getState().setCopilotPanelOpen(true);

            render(
                <StrictMode>
                    <AiSkillDetail />
                </StrictMode>
            );

            act(() => {
                vi.runAllTimers();
            });

            expect(useCopilotPanelStore.getState().copilotPanelOpen).toBe(true);
        } finally {
            vi.useRealTimers();
        }
    });

    describe('after Create With AI wrote a skill', () => {
        const renderDetailRoute = (skillId: string) =>
            render(
                <StrictMode>
                    <MemoryRouter initialEntries={[`/settings/ai/skills/${skillId}`]}>
                        <Routes>
                            <Route element={<AiSkillDetail />} path="/settings/ai/skills/:skillId" />
                        </Routes>
                    </MemoryRouter>
                </StrictMode>
            );

        afterEach(() => {
            useAiSkillsStore.setState({copilotPendingSkillId: null});
            useCopilotStore.setState({globalPanelConversationToken: null});
        });

        it('opens Copilot on the mounted page of the skill Copilot just wrote', () => {
            useAiSkillsStore.setState({copilotPendingSkillId: '1068'});

            renderDetailRoute('1068');

            const {context, pendingPrompt} = useCopilotStore.getState();

            expect(useCopilotPanelStore.getState().copilotPanelOpen).toBe(true);
            expect(context).toEqual({mode: MODE.BUILD, parameters: {}, source: Source.SKILLS});
            expect(pendingPrompt).toBeUndefined();
            expect(useAiSkillsStore.getState().copilotPendingSkillId).toBeNull();
        });

        it('leaves Copilot closed on another skill page', () => {
            useAiSkillsStore.setState({copilotPendingSkillId: '1068'});

            renderDetailRoute('7');

            expect(useCopilotPanelStore.getState().copilotPanelOpen).toBe(false);
            expect(useAiSkillsStore.getState().copilotPendingSkillId).toBe('1068');
        });
    });

    it('fetches the skill identified by the skillId prop instead of the route-driven store', () => {
        render(<AiSkillDetail skillId="7" />);

        expect(graphql.useAiSkillQuery).toHaveBeenCalledWith({id: '7'});
        expect(aiSkillDetailHookMock).not.toHaveBeenCalled();
    });

    describe('with a loaded skill', () => {
        beforeEach(() => {
            mockLoadedSkill();
        });

        it('keeps the file when removal is cancelled', async () => {
            render(<AiSkillDetail />);

            await userEvent.click(screen.getByRole('button', {name: 'Remove notes.txt'}));

            expect(screen.getByRole('alertdialog')).toHaveTextContent('permanently remove "notes.txt"');

            await userEvent.click(screen.getByRole('button', {name: 'Cancel'}));

            expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument();
            expect(handleRemoveFile).not.toHaveBeenCalled();
        });

        it('adds a file entered in the add file dialog', async () => {
            render(<AiSkillDetail />);

            await userEvent.click(screen.getByRole('button', {name: 'Add file'}));

            await userEvent.type(screen.getByLabelText('File Path'), 'scripts/extract.py');

            await userEvent.click(screen.getByRole('button', {name: 'Add'}));

            expect(handleAddFile).toHaveBeenCalledWith('scripts/extract.py');
        });

        it('opens the delete skill dialog from the toolbar and deletes on confirm', async () => {
            render(<AiSkillDetail />);

            act(() => {
                useAiSkillDetailToolbarStore.getState().handlers?.onDelete();
            });

            await userEvent.click(screen.getByRole('button', {name: 'Delete'}));

            expect(handleDelete).toHaveBeenCalledTimes(1);
            expect(screen.queryByRole('alertdialog')).not.toBeInTheDocument();
        });

        it('lets the toolbar offer the write actions to a member who may manage the skill', () => {
            render(<AiSkillDetail />);

            expect(useAiSkillDetailToolbarStore.getState().canManage).toBe(true);
        });

        it('hides the file write controls from a member who may not manage the skill', () => {
            canManageMock.mockReturnValue(false);

            render(<AiSkillDetail />);

            expect(screen.queryByRole('button', {name: 'Add file'})).not.toBeInTheDocument();
            expect(screen.queryByRole('button', {name: 'Remove notes.txt'})).not.toBeInTheDocument();
            expect(useAiSkillDetailToolbarStore.getState().canManage).toBe(false);
        });
    });
});
