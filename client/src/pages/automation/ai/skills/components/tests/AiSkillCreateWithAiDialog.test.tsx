import {render, resetAll, screen, userEvent} from '@/shared/util/test-utils';
import {afterEach, describe, expect, it, vi} from 'vitest';

import AiSkillCreateWithAiDialog from '../AiSkillCreateWithAiDialog';

const onOpenChange = vi.fn();
const onSubmit = vi.fn();

const renderDialog = (isCreating = false) =>
    render(<AiSkillCreateWithAiDialog isCreating={isCreating} onOpenChange={onOpenChange} onSubmit={onSubmit} open />);

afterEach(() => {
    resetAll();
    vi.clearAllMocks();
});

describe('AiSkillCreateWithAiDialog', () => {
    it('keeps Create disabled until the brief has text', async () => {
        const user = userEvent.setup();

        renderDialog();

        expect(screen.getByRole('button', {name: 'Create'})).toBeDisabled();

        await user.type(screen.getByLabelText('Prompt'), '   ');

        expect(screen.getByRole('button', {name: 'Create'})).toBeDisabled();
    });

    it('submits the trimmed brief and leaves closing to the caller', async () => {
        const user = userEvent.setup();

        renderDialog();

        await user.type(screen.getByLabelText('Prompt'), '  pero peric  ');
        await user.click(screen.getByRole('button', {name: 'Create'}));

        expect(onSubmit).toHaveBeenCalledWith('pero peric');
        expect(onOpenChange).not.toHaveBeenCalled();
    });

    it('submits with Cmd+Enter or Ctrl+Enter but not with a plain Enter', async () => {
        const user = userEvent.setup();

        renderDialog();

        const promptField = screen.getByLabelText('Prompt');

        await user.type(promptField, 'translate to croatian{Enter}');

        expect(onSubmit).not.toHaveBeenCalled();

        await user.keyboard('{Meta>}{Enter}{/Meta}');

        expect(onSubmit).toHaveBeenCalledTimes(1);

        await user.keyboard('{Control>}{Enter}{/Control}');

        expect(onSubmit).toHaveBeenCalledTimes(2);
        expect(onSubmit).toHaveBeenLastCalledWith('translate to croatian');
    });

    it('shows progress and ignores further submits while the draft skill is being saved', async () => {
        const user = userEvent.setup();

        renderDialog(true);

        await user.type(screen.getByLabelText('Prompt'), 'pero peric');

        const writingButton = screen.getByRole('button', {name: 'Writing skill...'});

        expect(writingButton).toBeDisabled();
        expect(writingButton.querySelector('.animate-spin')).not.toBeNull();

        await user.keyboard('{Meta>}{Enter}{/Meta}');

        expect(onSubmit).not.toHaveBeenCalled();
    });

    it('reports a Cancel click through onOpenChange', async () => {
        const user = userEvent.setup();

        renderDialog();

        await user.click(screen.getByRole('button', {name: 'Cancel'}));

        expect(onOpenChange).toHaveBeenCalledWith(false);
    });
});
