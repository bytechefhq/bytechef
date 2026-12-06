import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {render, resetAll, screen, windowResizeObserver} from '@/shared/util/test-utils';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import PropertyScriptCodeEditorDialog from '../PropertyScriptCodeEditorDialog';

const hoisted = vi.hoisted(() => {
    return {
        mockHandleCopilotClose: vi.fn(),
        mockHandleOpenChange: vi.fn(),
        mockHandleUnsavedChangesAlertDialogCancel: vi.fn(),
        mockHandleUnsavedChangesAlertDialogClose: vi.fn(),
        storeState: {
            copilotPanelOpen: false,
            unsavedChangesAlertDialogOpen: false,
        },
    };
});

vi.mock('../hooks', () => ({
    usePropertyScriptCodeEditorDialog: () => ({
        copilotPanelOpen: hoisted.storeState.copilotPanelOpen,
        handleCopilotClose: hoisted.mockHandleCopilotClose,
        handleOpenChange: hoisted.mockHandleOpenChange,
        handleUnsavedChangesAlertDialogCancel: hoisted.mockHandleUnsavedChangesAlertDialogCancel,
        handleUnsavedChangesAlertDialogClose: hoisted.mockHandleUnsavedChangesAlertDialogClose,
        unsavedChangesAlertDialogOpen: hoisted.storeState.unsavedChangesAlertDialogOpen,
    }),
}));

vi.mock('../PropertyScriptCodeEditorDialogToolbar', () => ({
    default: () => <div data-testid="toolbar">Toolbar</div>,
}));

vi.mock('../PropertyScriptCodeEditorDialogEditor', () => ({
    default: () => <div data-testid="editor">Editor</div>,
}));

vi.mock('../PropertyScriptCodeEditorDialogExecutionOutput', () => ({
    default: () => <div data-testid="execution-output">Execution Output</div>,
}));

vi.mock('../PropertyScriptCodeEditorDialogRightPanel', () => ({
    default: () => <div data-testid="right-panel">Right Panel</div>,
}));

vi.mock('@/shared/components/copilot/CopilotPanel', () => ({
    default: ({onClose, open}: {onClose: () => void; open: boolean}) =>
        open ? (
            <div data-testid="copilot-panel">
                Copilot Panel
                <button data-testid="copilot-close" onClick={onClose}>
                    Close
                </button>
            </div>
        ) : null,
}));

vi.mock('@/components/UnsavedChangesAlertDialog', () => ({
    default: ({onCancel, onClose, open}: {onCancel: () => void; onClose: () => void; open: boolean}) =>
        open ? (
            <div data-testid="unsaved-changes-dialog">
                <span>Unsaved Changes</span>

                <div>
                    <button data-testid="cancel-btn" onClick={onCancel}>
                        Cancel
                    </button>
                </div>

                <div>
                    <button data-testid="close-btn" onClick={onClose}>
                        Close
                    </button>
                </div>
            </div>
        ) : null,
}));

vi.mock('@/components/ui/resizable', () => ({
    ResizableHandle: () => <div data-testid="resizable-handle" />,
    ResizablePanel: ({children}: {children: React.ReactNode}) => <div data-testid="resizable-panel">{children}</div>,
    ResizablePanelGroup: ({children}: {children: React.ReactNode}) => (
        <div data-testid="resizable-panel-group">{children}</div>
    ),
}));

const renderWithProviders = (ui: React.ReactElement) => {
    return render(<TooltipProvider>{ui}</TooltipProvider>);
};

describe('PropertyScriptCodeEditorDialog', () => {
    const defaultProps = {
        language: 'javascript',
        onChange: vi.fn(),
        onClose: vi.fn(),
        value: 'const x = 1;',
        workflow: {
            id: 'workflow-1',
            tasks: [],
            version: 1,
        },
        workflowNodeName: 'testNode',
    };

    beforeEach(() => {
        windowResizeObserver();
        hoisted.storeState.copilotPanelOpen = false;
        hoisted.storeState.unsavedChangesAlertDialogOpen = false;
    });

    afterEach(() => {
        resetAll();
        vi.clearAllMocks();
    });

    describe('rendering', () => {
        it('should render the dialog with title', () => {
            renderWithProviders(<PropertyScriptCodeEditorDialog {...defaultProps} />);

            expect(screen.getByText('Edit Script')).toBeInTheDocument();
        });

        // The title used to be rendered as a sibling of DialogContent, which left a stray heading in
        // the page flow. Radix still wired aria-labelledby to it by id, so only containment catches it.
        it('should keep the title inside the dialog', () => {
            renderWithProviders(<PropertyScriptCodeEditorDialog {...defaultProps} />);

            expect(screen.getByRole('dialog')).toContainElement(screen.getByText('Edit Script'));
        });

        // The dialog spans the canvas rather than sitting on the sm/md/lg/xl scale, so it opts out of the family
        // width. Without that opt-out the scale's sm:w-[512px] won from 640 px up and the editor was clipped.
        it('should span the viewport instead of taking the family width', () => {
            renderWithProviders(<PropertyScriptCodeEditorDialog {...defaultProps} />);

            const dialog = screen.getByRole('dialog');

            expect(dialog).toHaveClass('w-[calc(100vw-80px)]');
            expect(dialog.className).not.toMatch(/\bsm:w-\[/);
        });

        it('should render the toolbar', () => {
            renderWithProviders(<PropertyScriptCodeEditorDialog {...defaultProps} />);

            expect(screen.getByTestId('toolbar')).toBeInTheDocument();
        });

        it('should render the editor', () => {
            renderWithProviders(<PropertyScriptCodeEditorDialog {...defaultProps} />);

            expect(screen.getByTestId('editor')).toBeInTheDocument();
        });

        it('should render the execution output', () => {
            renderWithProviders(<PropertyScriptCodeEditorDialog {...defaultProps} />);

            expect(screen.getByTestId('execution-output')).toBeInTheDocument();
        });

        it('should render the right panel', () => {
            renderWithProviders(<PropertyScriptCodeEditorDialog {...defaultProps} />);

            expect(screen.getByTestId('right-panel')).toBeInTheDocument();
        });

        it('should render resizable panels', () => {
            renderWithProviders(<PropertyScriptCodeEditorDialog {...defaultProps} />);

            expect(screen.getAllByTestId('resizable-panel-group')).toHaveLength(2);
            expect(screen.getAllByTestId('resizable-panel')).toHaveLength(4);
            expect(screen.getAllByTestId('resizable-handle')).toHaveLength(2);
        });
    });

    describe('copilot panel', () => {
        it('should not render copilot panel when copilotPanelOpen is false', () => {
            hoisted.storeState.copilotPanelOpen = false;

            renderWithProviders(<PropertyScriptCodeEditorDialog {...defaultProps} />);

            expect(screen.queryByTestId('copilot-panel')).not.toBeInTheDocument();
        });

        it('should render copilot panel when copilotPanelOpen is true', () => {
            hoisted.storeState.copilotPanelOpen = true;

            renderWithProviders(<PropertyScriptCodeEditorDialog {...defaultProps} />);

            expect(screen.getByTestId('copilot-panel')).toBeInTheDocument();
        });
    });

    describe('unsaved changes dialog', () => {
        it('should not render unsaved changes dialog when closed', () => {
            hoisted.storeState.unsavedChangesAlertDialogOpen = false;

            renderWithProviders(<PropertyScriptCodeEditorDialog {...defaultProps} />);

            expect(screen.queryByTestId('unsaved-changes-dialog')).not.toBeInTheDocument();
        });

        it('should render unsaved changes dialog when open', () => {
            hoisted.storeState.unsavedChangesAlertDialogOpen = true;

            renderWithProviders(<PropertyScriptCodeEditorDialog {...defaultProps} />);

            expect(screen.getByTestId('unsaved-changes-dialog')).toBeInTheDocument();
        });
    });
});
