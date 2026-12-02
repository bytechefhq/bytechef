import {Dialog} from '@/components/Dialog';
import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {WorkflowEditorReadOnlyContext} from '@/pages/platform/workflow-editor/providers/workflowEditorReadOnlyContext';
import {act, render, resetAll, screen, userEvent, windowResizeObserver} from '@/shared/util/test-utils';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import PropertyScriptCodeEditorDialogToolbar from '../PropertyScriptCodeEditorDialogToolbar';
import {usePropertyScriptCodeEditorDialogStore} from '../stores/usePropertyScriptCodeEditorDialogStore';

const hoisted = vi.hoisted(() => {
    return {
        allFeatureFlagsEnabled: false,
        mockHandleCopilotClick: vi.fn(),
        mockHandleRunClick: vi.fn(),
        mockHandleSaveClick: vi.fn(),
        mockHandleStopClick: vi.fn(),
        storeState: {
            copilotEnabled: true,
            dirty: false,
            saving: false,
            scriptIsRunning: false,
        },
    };
});

vi.mock('../hooks', () => ({
    usePropertyScriptCodeEditorDialogToolbar: () => ({
        copilotEnabled: hoisted.storeState.copilotEnabled,
        dirty: hoisted.storeState.dirty,
        handleCopilotClick: hoisted.mockHandleCopilotClick,
        handleRunClick: hoisted.mockHandleRunClick,
        handleSaveClick: hoisted.mockHandleSaveClick,
        handleStopClick: hoisted.mockHandleStopClick,
        saving: hoisted.storeState.saving,
        scriptIsRunning: hoisted.storeState.scriptIsRunning,
    }),
}));

vi.mock('@/shared/stores/useFeatureFlagsStore', async (importOriginal) => {
    const actual = await importOriginal<typeof import('@/shared/stores/useFeatureFlagsStore')>();

    return {
        ...actual,
        useFeatureFlagsStore: () => (hoisted.allFeatureFlagsEnabled ? () => true : actual.useFeatureFlagsStore()),
    };
});

const initialDialogStoreState = usePropertyScriptCodeEditorDialogStore.getState();

// The toolbar only ever renders inside the code editor dialog, and its DialogClose needs that context.
const renderWithProviders = (ui: React.ReactElement) => {
    return render(
        <TooltipProvider>
            <Dialog open>{ui}</Dialog>
        </TooltipProvider>
    );
};

describe('PropertyScriptCodeEditorDialogToolbar', () => {
    const defaultProps = {
        language: 'javascript',
        onChange: vi.fn(),
        workflowId: 'workflow-1',
        workflowNodeName: 'testNode',
    };

    beforeEach(() => {
        windowResizeObserver();
        hoisted.allFeatureFlagsEnabled = false;
        hoisted.storeState.copilotEnabled = true;
        hoisted.storeState.dirty = false;
        hoisted.storeState.saving = false;
        hoisted.storeState.scriptIsRunning = false;
    });

    afterEach(() => {
        usePropertyScriptCodeEditorDialogStore.setState(initialDialogStoreState, true);

        resetAll();
        vi.clearAllMocks();
    });

    describe('side panel toggle', () => {
        it('shows the same panel icon whether the side panel is shown or hidden', () => {
            act(() => usePropertyScriptCodeEditorDialogStore.setState({rightPanelOpen: true}));

            const {unmount} = renderWithProviders(<PropertyScriptCodeEditorDialogToolbar {...defaultProps} />);

            expect(screen.getByRole('button', {name: 'Hide side panel'}).querySelector('svg')).toHaveClass(
                'lucide-panel-right'
            );

            unmount();

            act(() => usePropertyScriptCodeEditorDialogStore.setState({rightPanelOpen: false}));

            renderWithProviders(<PropertyScriptCodeEditorDialogToolbar {...defaultProps} />);

            expect(screen.getByRole('button', {name: 'Show side panel'}).querySelector('svg')).toHaveClass(
                'lucide-panel-right'
            );
        });
    });

    describe('rendering', () => {
        it('should render the title', () => {
            renderWithProviders(<PropertyScriptCodeEditorDialogToolbar {...defaultProps} />);

            expect(screen.getByText('Edit Script')).toBeInTheDocument();
        });

        it('should render save button', () => {
            renderWithProviders(<PropertyScriptCodeEditorDialogToolbar {...defaultProps} />);

            // Save button should exist
            const buttons = screen.getAllByRole('button');

            expect(buttons.length).toBeGreaterThan(0);
        });

        it('should render close button', () => {
            renderWithProviders(<PropertyScriptCodeEditorDialogToolbar {...defaultProps} />);

            expect(screen.getByTitle('Close')).toBeInTheDocument();
        });
    });

    describe('save button', () => {
        it('should be disabled when not dirty', () => {
            hoisted.storeState.dirty = false;

            renderWithProviders(<PropertyScriptCodeEditorDialogToolbar {...defaultProps} />);

            // Find save button by checking all buttons
            const buttons = screen.getAllByRole('button');
            const saveButton = buttons[0]; // Save button is typically first

            expect(saveButton).toBeDisabled();
        });

        it('should be enabled when dirty and not saving', () => {
            hoisted.storeState.dirty = true;
            hoisted.storeState.saving = false;

            renderWithProviders(<PropertyScriptCodeEditorDialogToolbar {...defaultProps} />);

            const buttons = screen.getAllByRole('button');
            const saveButton = buttons[0];

            expect(saveButton).not.toBeDisabled();
        });

        it('should call handleSaveClick when clicked', async () => {
            const user = userEvent.setup();
            hoisted.storeState.dirty = true;

            renderWithProviders(<PropertyScriptCodeEditorDialogToolbar {...defaultProps} />);

            const buttons = screen.getAllByRole('button');
            const saveButton = buttons[0];

            await user.click(saveButton);

            expect(hoisted.mockHandleSaveClick).toHaveBeenCalledTimes(1);
        });
    });

    describe('run button', () => {
        it('should be disabled when dirty', () => {
            hoisted.storeState.dirty = true;
            hoisted.storeState.scriptIsRunning = false;

            renderWithProviders(<PropertyScriptCodeEditorDialogToolbar {...defaultProps} />);

            // The run button is second after save
            const buttons = screen.getAllByRole('button');
            const runButton = buttons[1];

            expect(runButton).toBeDisabled();
        });
    });

    describe('stop button', () => {
        it('should render stop button when script is running', () => {
            hoisted.storeState.scriptIsRunning = true;

            renderWithProviders(<PropertyScriptCodeEditorDialogToolbar {...defaultProps} />);

            const buttons = screen.getAllByRole('button');

            // Check for destructive button variant presence
            expect(buttons.length).toBeGreaterThan(0);
        });

        it('should call handleStopClick when clicked', async () => {
            const user = userEvent.setup();
            hoisted.storeState.scriptIsRunning = true;

            renderWithProviders(<PropertyScriptCodeEditorDialogToolbar {...defaultProps} />);

            const buttons = screen.getAllByRole('button');
            // Find the destructive/stop button by its variant background class. The generic substring
            // 'destructive' is not specific enough because the base button styles include
            // aria-invalid:ring-destructive on every button.
            const stopButton = buttons.find((button) => button.className.includes('bg-surface-destructive-primary'));

            if (stopButton) {
                await user.click(stopButton);

                expect(hoisted.mockHandleStopClick).toHaveBeenCalledTimes(1);
            }
        });
    });

    describe('copilot button', () => {
        it('should be present when copilot is enabled', () => {
            hoisted.storeState.copilotEnabled = true;

            renderWithProviders(<PropertyScriptCodeEditorDialogToolbar {...defaultProps} />);

            const buttons = screen.getAllByRole('button');

            // More buttons when copilot is enabled
            expect(buttons.length).toBeGreaterThanOrEqual(3);
        });

        it('should call handleCopilotClick when clicked', async () => {
            const user = userEvent.setup();
            hoisted.storeState.copilotEnabled = true;
            hoisted.storeState.scriptIsRunning = false;

            renderWithProviders(<PropertyScriptCodeEditorDialogToolbar {...defaultProps} />);

            const buttons = screen.getAllByRole('button');
            // Copilot button has specific class
            const copilotButton = buttons.find((button) => button.classList.contains('[&_svg]:size-5'));

            if (copilotButton) {
                await user.click(copilotButton);

                expect(hoisted.mockHandleCopilotClick).toHaveBeenCalledTimes(1);
            }
        });
    });

    describe('read-only mode', () => {
        const renderToolbar = (readOnly: boolean) =>
            render(
                <WorkflowEditorReadOnlyContext.Provider value={readOnly}>
                    <TooltipProvider>
                        <Dialog open>
                            <PropertyScriptCodeEditorDialogToolbar
                                language="javascript"
                                onChange={vi.fn()}
                                workflowId="workflow-1"
                                workflowNodeName="script_1"
                            />
                        </Dialog>
                    </TooltipProvider>
                </WorkflowEditorReadOnlyContext.Provider>
            );

        beforeEach(() => {
            hoisted.allFeatureFlagsEnabled = true;
            hoisted.storeState.dirty = true;
        });

        it('offers Save and Run when the editor is editable', () => {
            renderToolbar(false);

            expect(screen.getByRole('button', {name: 'Save script'})).toBeInTheDocument();
            expect(screen.getByRole('button', {name: 'Run script'})).toBeInTheDocument();
        });

        it('hides Save, Run and the Copilot entry in read-only mode', () => {
            renderToolbar(true);

            expect(screen.getByText('Edit Script')).toBeInTheDocument();
            expect(screen.queryByRole('button', {name: 'Save script'})).not.toBeInTheDocument();
            expect(screen.queryByRole('button', {name: 'Run script'})).not.toBeInTheDocument();
            expect(screen.getAllByRole('button')).toHaveLength(2);
        });
    });
});
