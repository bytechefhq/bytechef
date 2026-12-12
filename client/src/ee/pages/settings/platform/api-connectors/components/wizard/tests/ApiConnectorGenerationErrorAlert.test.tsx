import {Source} from '@/shared/components/copilot/stores/useCopilotStore';
import {applicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {render, screen} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import {useApiConnectorWizardStore} from '../../../stores/useApiConnectorWizardStore';
import ApiConnectorGenerationErrorAlert from '../ApiConnectorGenerationErrorAlert';

const hoisted = vi.hoisted(() => ({
    openCopilot: vi.fn(),
}));

vi.mock('@/shared/components/copilot/hooks/useOpenCopilot', () => ({
    default: () => hoisted.openCopilot,
}));

const setCopilotEnabled = (enabled: boolean) => {
    const {ai} = applicationInfoStore.getState();

    applicationInfoStore.setState({ai: {...ai, copilot: {...ai.copilot, enabled}}});
};

describe('ApiConnectorGenerationErrorAlert', () => {
    beforeEach(() => {
        hoisted.openCopilot.mockReset();
        useApiConnectorWizardStore.getState().reset();
        setCopilotEnabled(true);
    });

    it('renders nothing without an error', () => {
        const {container} = render(<ApiConnectorGenerationErrorAlert />);

        expect(container).toBeEmptyDOMElement();
    });

    it('shows the error and opens the copilot with the failed generation job', async () => {
        useApiConnectorWizardStore.setState({error: 'Failed to fetch documentation: HTTP 403', failedJobId: 'job-1'});

        render(<ApiConnectorGenerationErrorAlert />);

        expect(screen.getByText('Failed to fetch documentation: HTTP 403')).toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: 'Ask Copilot'}));

        expect(hoisted.openCopilot).toHaveBeenCalledWith({
            parameters: {generationJobId: 'job-1'},
            source: Source.API_CONNECTOR,
        });
    });

    it('shows only the error when no generation job was started', () => {
        useApiConnectorWizardStore.setState({error: 'The AI service is not configured'});

        render(<ApiConnectorGenerationErrorAlert />);

        expect(screen.getByText('The AI service is not configured')).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Ask Copilot'})).not.toBeInTheDocument();
    });

    it('hides the copilot button when the copilot is disabled', () => {
        setCopilotEnabled(false);
        useApiConnectorWizardStore.setState({error: 'Generation failed', failedJobId: 'job-1'});

        render(<ApiConnectorGenerationErrorAlert />);

        expect(screen.queryByRole('button', {name: 'Ask Copilot'})).not.toBeInTheDocument();
    });
});
