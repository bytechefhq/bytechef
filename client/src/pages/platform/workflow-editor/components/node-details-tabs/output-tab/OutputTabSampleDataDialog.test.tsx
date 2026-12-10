import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {applicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {
    act,
    fireEvent,
    render,
    resetAll,
    screen,
    userEvent,
    waitFor,
    windowResizeObserver,
} from '@/shared/util/test-utils';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import OutputTabSampleDataDialog from './OutputTabSampleDataDialog';

const hoisted = vi.hoisted(() => ({
    onApply: undefined as ((value: string) => void) | undefined,
}));

vi.mock('./hooks/useSampleOutputCopilot', async (importOriginal) => {
    const actual = await importOriginal<typeof import('./hooks/useSampleOutputCopilot')>();

    return {
        useSampleOutputCopilot: (params: Parameters<typeof actual.useSampleOutputCopilot>[0]) => {
            hoisted.onApply = params.onApply;

            return actual.useSampleOutputCopilot(params);
        },
    };
});

vi.mock('@/shared/components/copilot/CopilotPanel', () => ({
    default: ({open}: {open: boolean}) => <div data-open={String(open)} data-testid="copilot-panel" />,
}));

// Mock the lazy-loaded Monaco Editor
vi.mock('@/shared/components/MonacoEditorWrapper', () => ({
    default: ({
        onChange,
        onMount,
        value,
    }: {
        onChange: (value: string | undefined) => void;
        onMount: (editor: {focus: () => void}) => void;
        value: string;
    }) => {
        // Call onMount with a mock editor on first render
        if (onMount) {
            setTimeout(() => onMount({focus: vi.fn()}), 0);
        }

        return (
            <textarea
                data-testid="mock-monaco-editor"
                onChange={(event) => onChange(event.target.value)}
                value={value}
            />
        );
    },
}));

const mockOnClose = vi.fn();
const mockOnUpload = vi.fn();

beforeEach(() => {
    windowResizeObserver();
});

afterEach(() => {
    resetAll();
    vi.clearAllMocks();
});

const renderDialog = (props: Partial<Parameters<typeof OutputTabSampleDataDialog>[0]> = {}) => {
    return render(
        <TooltipProvider>
            <OutputTabSampleDataDialog onClose={mockOnClose} onUpload={mockOnUpload} open={true} {...props} />
        </TooltipProvider>
    );
};

describe('OutputTabSampleDataDialog', () => {
    describe('rendering', () => {
        it('should render the dialog when open is true', async () => {
            renderDialog();

            expect(await screen.findByRole('dialog')).toBeInTheDocument();
        });

        it('should not render the dialog when open is false', () => {
            renderDialog({open: false});

            expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
        });

        it('should render the dialog title', async () => {
            renderDialog();

            expect(await screen.findByText('Upload Sample Output Data')).toBeInTheDocument();
        });

        it('should render the dialog description', async () => {
            renderDialog();

            expect(
                await screen.findByText(
                    "Chat with the assistant or edit the JSON directly. Click Upload when you're done."
                )
            ).toBeInTheDocument();
        });

        it('should render the Upload button', async () => {
            renderDialog();

            expect(await screen.findByRole('button', {name: 'Upload'})).toBeInTheDocument();
        });

        it('should render the Monaco editor', async () => {
            renderDialog();

            expect(await screen.findByTestId('mock-monaco-editor')).toBeInTheDocument();
        });
    });

    describe('Upload button state', () => {
        it('should disable Upload button when editor is empty', async () => {
            renderDialog();

            expect(await screen.findByRole('button', {name: 'Upload'})).toBeDisabled();
        });

        it('should disable Upload button when JSON is invalid', async () => {
            const user = userEvent.setup();

            renderDialog();

            const editor = await screen.findByTestId('mock-monaco-editor');

            await user.clear(editor);
            await user.type(editor, 'invalid json');

            expect(screen.getByRole('button', {name: 'Upload'})).toBeDisabled();
        });

        it('should enable Upload button when valid JSON is entered', async () => {
            renderDialog();

            const editor = await screen.findByTestId('mock-monaco-editor');

            fireEvent.change(editor, {target: {value: '{"name": "test"}'}});

            expect(screen.getByRole('button', {name: 'Upload'})).toBeEnabled();
        });
    });

    describe('placeholder prop', () => {
        it('should display placeholder value in editor when provided', async () => {
            const placeholder = {key: 'value'};

            renderDialog({placeholder});

            const editor = (await screen.findByTestId('mock-monaco-editor')) as HTMLTextAreaElement;

            expect(editor.value).toContain('"key"');
            expect(editor.value).toContain('"value"');
        });

        it('should enable Upload button when placeholder contains valid data', async () => {
            const placeholder = {key: 'value'};

            renderDialog({placeholder});

            expect(await screen.findByRole('button', {name: 'Upload'})).toBeEnabled();
        });

        it('should not display placeholder when empty object is provided', async () => {
            const placeholder = {};

            renderDialog({placeholder});

            const editor = (await screen.findByTestId('mock-monaco-editor')) as HTMLTextAreaElement;

            expect(editor.value).toBe('');
        });
    });

    describe('loading state', () => {
        it('should show a skeleton until the editor mounts when a value is defined', async () => {
            renderDialog({placeholder: {key: 'value'}});

            expect(screen.getByTestId('sample-data-editor-skeleton')).toBeInTheDocument();

            await waitFor(() => {
                expect(screen.queryByTestId('sample-data-editor-skeleton')).not.toBeInTheDocument();
            });
        });

        it('should not show a skeleton when no value is defined', async () => {
            renderDialog();

            expect(screen.queryByTestId('sample-data-editor-skeleton')).not.toBeInTheDocument();

            await waitFor(() => {
                expect(document.querySelector('#monaco-placeholder')).toBeInTheDocument();
            });
        });

        it('should never show the editor placeholder when a value is defined', async () => {
            renderDialog({placeholder: {key: 'value'}});

            expect(document.querySelector('#monaco-placeholder')).not.toBeInTheDocument();

            await waitFor(() => {
                expect(screen.queryByTestId('sample-data-editor-skeleton')).not.toBeInTheDocument();
            });

            expect(document.querySelector('#monaco-placeholder')).not.toBeInTheDocument();
        });
    });

    describe('upload functionality', () => {
        it('should call onUpload with stringified JSON when Upload is clicked', async () => {
            const user = userEvent.setup();

            renderDialog();

            const editor = await screen.findByTestId('mock-monaco-editor');

            fireEvent.change(editor, {target: {value: '{"test": 123}'}});

            const uploadButton = screen.getByRole('button', {name: 'Upload'});

            await user.click(uploadButton);

            expect(mockOnUpload).toHaveBeenCalledWith('{"test":123}');
        });

        it('should not call onUpload when Upload is clicked with invalid JSON', async () => {
            const user = userEvent.setup();

            renderDialog();

            const editor = await screen.findByTestId('mock-monaco-editor');

            await user.clear(editor);
            await user.type(editor, 'not json');

            const uploadButton = screen.getByRole('button', {name: 'Upload'});

            // Button should be disabled, so onUpload shouldn't be called
            expect(uploadButton).toBeDisabled();
            expect(mockOnUpload).not.toHaveBeenCalled();
        });
    });

    describe('cursor stability (raw value preservation)', () => {
        it('should preserve the raw input value without reformatting', async () => {
            renderDialog();

            const editor = (await screen.findByTestId('mock-monaco-editor')) as HTMLTextAreaElement;

            // Type compact JSON without formatting
            const compactJson = '{"a":1}';

            fireEvent.change(editor, {target: {value: compactJson}});

            // The value should remain as typed, not reformatted
            expect(editor.value).toBe(compactJson);
        });
    });

    describe('dialog close behavior', () => {
        it('should call onClose when dialog is closed', async () => {
            const user = userEvent.setup();

            renderDialog();

            // Find and click the close button
            const closeButton = await screen.findByRole('button', {name: 'Close'});

            await user.click(closeButton);

            expect(mockOnClose).toHaveBeenCalled();
        });
    });

    describe('file upload mode', () => {
        it('should not render the file picker when file upload is not enabled', async () => {
            renderDialog();

            await screen.findByRole('dialog');

            expect(screen.queryByLabelText('Sample file')).not.toBeInTheDocument();
        });

        it('should show only the file picker, with Upload disabled until a file is chosen', async () => {
            renderDialog({fileUploadEnabled: true});

            expect(await screen.findByLabelText('Sample file')).toBeInTheDocument();
            expect(screen.queryByTestId('mock-monaco-editor')).not.toBeInTheDocument();
            expect(screen.queryByRole('tab')).not.toBeInTheDocument();
            expect(screen.getByRole('button', {name: 'Upload'})).toBeDisabled();
        });

        it('should call onFileUpload with the chosen file when Upload is clicked', async () => {
            const mockOnFileUpload = vi.fn();
            const user = userEvent.setup();

            renderDialog({fileUploadEnabled: true, onFileUpload: mockOnFileUpload});

            const file = new File(['a,b\n1,2'], 'sample.csv', {type: 'text/csv'});

            await user.upload(await screen.findByLabelText('Sample file'), file);
            await user.click(screen.getByRole('button', {name: 'Upload'}));

            expect(mockOnFileUpload).toHaveBeenCalledWith(file);
            expect(mockOnUpload).not.toHaveBeenCalled();
        });
    });

    describe('copilot', () => {
        beforeEach(() => {
            applicationInfoStore.setState((state) => ({
                ...state,
                ai: {...state.ai, copilot: {enabled: true}},
            }));
        });

        afterEach(() => {
            applicationInfoStore.setState((state) => ({
                ...state,
                ai: {...state.ai, copilot: {enabled: false}},
            }));
        });

        it('should not show the Copilot button when copilot is disabled', async () => {
            applicationInfoStore.setState((state) => ({
                ...state,
                ai: {...state.ai, copilot: {enabled: false}},
            }));

            renderDialog();

            await screen.findByRole('dialog');

            expect(screen.queryByRole('button', {name: 'Copilot'})).not.toBeInTheDocument();
            expect(screen.queryByTestId('copilot-panel')).not.toBeInTheDocument();
        });

        it('should not show the Copilot button in file upload mode', async () => {
            renderDialog({fileUploadEnabled: true});

            await screen.findByRole('dialog');

            expect(screen.queryByRole('button', {name: 'Copilot'})).not.toBeInTheDocument();
        });

        it('should open and close the Copilot panel from the header button', async () => {
            const user = userEvent.setup();

            renderDialog({workflowId: 'workflow-1', workflowNodeName: 'openAi_1'});

            const copilotButton = await screen.findByRole('button', {name: 'Copilot'});

            expect(screen.getByTestId('copilot-panel')).toHaveAttribute('data-open', 'false');

            await user.click(copilotButton);

            expect(screen.getByTestId('copilot-panel')).toHaveAttribute('data-open', 'true');

            await user.click(copilotButton);

            expect(screen.getByTestId('copilot-panel')).toHaveAttribute('data-open', 'false');
        });

        it('should call onClose when the dialog is closed with copilot available', async () => {
            const user = userEvent.setup();

            renderDialog();

            await user.click(await screen.findByRole('button', {name: 'Close'}));

            expect(mockOnClose).toHaveBeenCalled();
        });

        it('should put a value applied by the Copilot into the editor', async () => {
            renderDialog();

            const editor = (await screen.findByTestId('mock-monaco-editor')) as HTMLTextAreaElement;

            act(() => {
                hoisted.onApply?.('{"applied":true}');
            });

            expect(editor.value).toBe('{"applied":true}');
            expect(screen.getByRole('button', {name: 'Upload'})).toBeEnabled();

            act(() => {
                hoisted.onApply?.('not json');
            });

            expect(editor.value).toBe('not json');
            expect(screen.getByRole('button', {name: 'Upload'})).toBeDisabled();
        });

        it('should clear the editor when its content is deleted', async () => {
            renderDialog({placeholder: {key: 'value'}});

            const editor = (await screen.findByTestId('mock-monaco-editor')) as HTMLTextAreaElement;

            fireEvent.change(editor, {target: {value: ''}});

            expect(editor.value).toBe('');
            expect(screen.getByRole('button', {name: 'Upload'})).toBeDisabled();
        });
    });
});
