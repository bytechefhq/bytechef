import {MODE, Source} from '@/shared/components/copilot/stores/useCopilotStore';
import {applicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {act, fireEvent, render, screen} from '@testing-library/react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import {useCopilotEmptyWorkflowHintStore} from '../../stores/useCopilotEmptyWorkflowHintStore';
import CopilotEmptyWorkflowHint from '../CopilotEmptyWorkflowHint';

const HINT_LABEL = 'Describe your workflow and Copilot will build it';

const hoisted = vi.hoisted(() => ({
    openCopilotMock: vi.fn(),
}));

vi.mock('@/shared/components/copilot/hooks/useOpenCopilot', () => ({
    default: () => hoisted.openCopilotMock,
}));

const setCopilotEnabled = (enabled: boolean) => {
    const {ai} = applicationInfoStore.getState();

    applicationInfoStore.setState({ai: {...ai, copilot: {...ai.copilot, enabled}}});
};

describe('CopilotEmptyWorkflowHint', () => {
    beforeEach(() => {
        localStorage.clear();

        hoisted.openCopilotMock.mockReset();

        useCopilotEmptyWorkflowHintStore.setState({available: true, covered: false, dismissed: false});

        setCopilotEnabled(true);
    });

    it('opens the Copilot in build mode', () => {
        render(<CopilotEmptyWorkflowHint />);

        fireEvent.click(screen.getByRole('button', {name: HINT_LABEL}));

        expect(hoisted.openCopilotMock).toHaveBeenCalledWith(
            expect.objectContaining({mode: MODE.BUILD, source: Source.WORKFLOW_EDITOR})
        );
    });

    it('stays closed once closed', () => {
        const {unmount} = render(<CopilotEmptyWorkflowHint />);

        fireEvent.click(screen.getByRole('button', {name: 'Close the Copilot hint'}));

        expect(screen.queryByRole('button', {name: HINT_LABEL})).not.toBeInTheDocument();
        expect(localStorage.getItem('bytechef.copilot-empty-workflow-hint')).toContain('"dismissed":true');

        unmount();

        render(<CopilotEmptyWorkflowHint />);

        expect(screen.queryByRole('button', {name: HINT_LABEL})).not.toBeInTheDocument();
    });

    it('renders nothing when the Copilot is disabled', () => {
        setCopilotEnabled(false);

        render(<CopilotEmptyWorkflowHint />);

        expect(screen.queryByRole('button', {name: HINT_LABEL})).not.toBeInTheDocument();
    });

    it('hides while the canvas around it is covered', () => {
        render(<CopilotEmptyWorkflowHint />);

        act(() => useCopilotEmptyWorkflowHintStore.getState().setCovered(true));

        expect(screen.queryByRole('button', {name: HINT_LABEL})).not.toBeInTheDocument();

        act(() => useCopilotEmptyWorkflowHintStore.getState().setCovered(false));

        expect(screen.getByRole('button', {name: HINT_LABEL})).toBeInTheDocument();
    });

    it('renders nothing when the editor hides the Copilot', () => {
        useCopilotEmptyWorkflowHintStore.setState({available: false});

        render(<CopilotEmptyWorkflowHint />);

        expect(screen.queryByRole('button', {name: HINT_LABEL})).not.toBeInTheDocument();
    });
});
