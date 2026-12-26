import {render, resetAll, screen, userEvent, windowResizeObserver} from '@/shared/util/test-utils';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import AutomationDialog from '../AutomationDialog';

vi.mock('@/shared/hooks/useHasEmbeddedScope', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/hooks/useHasEmbeddedScope')>()),
    useHasEmbeddedScope: () => true,
}));

const onClose = vi.fn();
const onSubmit = vi.fn();

beforeEach(() => {
    windowResizeObserver();
});

afterEach(() => {
    resetAll();
    vi.clearAllMocks();
});

describe('AutomationDialog', () => {
    describe('create mode', () => {
        it('should render the create title and description', () => {
            render(<AutomationDialog onClose={onClose} onSubmit={onSubmit} />);

            expect(screen.getByText('Create Workflow')).toBeInTheDocument();
            expect(screen.getByText('Create a new workflow by filling out the form below.')).toBeInTheDocument();
        });

        it('should render empty fields', () => {
            render(<AutomationDialog onClose={onClose} onSubmit={onSubmit} />);

            expect(screen.getByLabelText('Label')).toHaveValue('');
            expect(screen.getByLabelText('Description')).toHaveValue('');
        });
    });

    describe('edit mode', () => {
        it('should render the edit title and description', () => {
            render(
                <AutomationDialog
                    onClose={onClose}
                    onSubmit={onSubmit}
                    workflow={{description: 'Existing description', label: 'Existing label'}}
                />
            );

            expect(screen.getByText('Edit Workflow')).toBeInTheDocument();
            expect(screen.getByText("Update the workflow's label and description.")).toBeInTheDocument();
        });

        it('should prefill the fields from the workflow', () => {
            render(
                <AutomationDialog
                    onClose={onClose}
                    onSubmit={onSubmit}
                    workflow={{description: 'Existing description', label: 'Existing label'}}
                />
            );

            expect(screen.getByLabelText('Label')).toHaveValue('Existing label');
            expect(screen.getByLabelText('Description')).toHaveValue('Existing description');
        });
    });

    describe('dialog chrome', () => {
        it('should render the close, cancel and save controls', () => {
            render(<AutomationDialog onClose={onClose} onSubmit={onSubmit} />);

            expect(screen.getByRole('button', {name: 'Close'})).toBeInTheDocument();
            expect(screen.getByRole('button', {name: 'Cancel'})).toBeInTheDocument();
            expect(screen.getByRole('button', {name: 'Save'})).toBeInTheDocument();
        });

        it('should keep the cancel button out of the form submission', () => {
            render(<AutomationDialog onClose={onClose} onSubmit={onSubmit} />);

            expect(screen.getByRole('button', {name: 'Cancel'})).toHaveAttribute('type', 'button');
        });
    });

    describe('interactions', () => {
        it('should call onClose when cancel is clicked', async () => {
            const user = userEvent.setup();

            render(<AutomationDialog onClose={onClose} onSubmit={onSubmit} />);

            await user.click(screen.getByRole('button', {name: 'Cancel'}));

            expect(onClose).toHaveBeenCalledTimes(1);
        });

        it('should call onClose when the close button is clicked', async () => {
            const user = userEvent.setup();

            render(<AutomationDialog onClose={onClose} onSubmit={onSubmit} />);

            await user.click(screen.getByRole('button', {name: 'Close'}));

            expect(onClose).toHaveBeenCalledTimes(1);
        });

        it('should submit the entered values', async () => {
            const user = userEvent.setup();

            render(<AutomationDialog onClose={onClose} onSubmit={onSubmit} />);

            await user.type(screen.getByLabelText('Label'), 'New workflow');
            await user.click(screen.getByRole('button', {name: 'Save'}));

            expect(onSubmit).toHaveBeenCalledWith(expect.objectContaining({label: 'New workflow'}));
        });

        it('should not submit without a label', async () => {
            const user = userEvent.setup();

            render(<AutomationDialog onClose={onClose} onSubmit={onSubmit} />);

            await user.click(screen.getByRole('button', {name: 'Save'}));

            expect(onSubmit).not.toHaveBeenCalled();
        });
    });

    describe('multiple copies', () => {
        it('should hide the multiple copies switch unless asked to show it', () => {
            render(<AutomationDialog onClose={onClose} onSubmit={onSubmit} workflow={{label: 'Agent template'}} />);

            expect(screen.queryByRole('switch', {name: 'Users can make more than one copy'})).not.toBeInTheDocument();
        });

        it('should show the multiple copies switch with the workflow value', () => {
            render(
                <AutomationDialog
                    onClose={onClose}
                    onSubmit={onSubmit}
                    showMultipleCopiesAllowed
                    workflow={{label: 'Agent template', multipleCopiesAllowed: true}}
                />
            );

            expect(screen.getByRole('switch', {name: 'Users can make more than one copy'})).toBeChecked();
        });

        it('should submit the multiple copies value', async () => {
            const user = userEvent.setup();

            render(
                <AutomationDialog
                    onClose={onClose}
                    onSubmit={onSubmit}
                    showMultipleCopiesAllowed
                    workflow={{label: 'Agent template'}}
                />
            );

            await user.click(screen.getByRole('switch', {name: 'Users can make more than one copy'}));
            await user.click(screen.getByRole('button', {name: 'Save'}));

            expect(onSubmit).toHaveBeenCalledWith(expect.objectContaining({multipleCopiesAllowed: true}));
        });
    });

    describe('references', () => {
        it('should hide the references switch unless asked to show it', () => {
            render(<AutomationDialog onClose={onClose} onSubmit={onSubmit} workflow={{label: 'Agent template'}} />);

            expect(screen.queryByRole('switch', {name: 'Users can add it as a reference'})).not.toBeInTheDocument();
        });

        it('should show the references switch on by default', () => {
            render(
                <AutomationDialog
                    onClose={onClose}
                    onSubmit={onSubmit}
                    showReferencesAllowed
                    workflow={{label: 'Agent template'}}
                />
            );

            expect(screen.getByRole('switch', {name: 'Users can add it as a reference'})).toBeChecked();
        });

        it('should submit references turned off', async () => {
            const user = userEvent.setup();

            render(
                <AutomationDialog
                    onClose={onClose}
                    onSubmit={onSubmit}
                    showReferencesAllowed
                    workflow={{label: 'Agent template', referencesAllowed: true}}
                />
            );

            await user.click(screen.getByRole('switch', {name: 'Users can add it as a reference'}));
            await user.click(screen.getByRole('button', {name: 'Save'}));

            expect(onSubmit).toHaveBeenCalledWith(expect.objectContaining({referencesAllowed: false}));
        });
    });
});
