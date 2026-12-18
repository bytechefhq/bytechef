import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import useCodeWorkflowHeaderStore from '@/pages/platform/code-workflow/stores/useCodeWorkflowHeaderStore';
import {applicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {fireEvent, render, screen} from '@testing-library/react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import CodeWorkflowHeaderActions from './CodeWorkflowHeaderActions';

const renderActions = () =>
    render(
        <TooltipProvider>
            <CodeWorkflowHeaderActions />
        </TooltipProvider>
    );

describe('CodeWorkflowHeaderActions', () => {
    beforeEach(() => {
        useCodeWorkflowHeaderStore.getState().reset();

        applicationInfoStore.setState((state) => ({...state, ai: {...state.ai, copilot: {enabled: true}}}));
    });

    it('renders nothing until the editor publishes its state', () => {
        const {container} = renderActions();

        expect(container).toBeEmptyDOMElement();
    });

    it('disables test configuration until the source declares something to configure', () => {
        useCodeWorkflowHeaderStore.getState().setCodeWorkflowHeaderState({
            onSaveClick: () => {},
            onTestConfigurationClick: () => {},
            testConfigurationDisabled: true,
        });

        renderActions();

        expect(screen.getByRole('button', {name: 'Test Configuration'})).toBeDisabled();
    });

    it('opens the Copilot from its button', () => {
        const onCopilotClick = vi.fn();

        useCodeWorkflowHeaderStore.getState().setCodeWorkflowHeaderState({onCopilotClick, onSaveClick: () => {}});

        renderActions();

        fireEvent.click(screen.getByRole('button', {name: 'Open Copilot panel'}));

        expect(onCopilotClick).toHaveBeenCalledTimes(1);
    });

    it('shows no Copilot button when the Copilot is turned off', () => {
        applicationInfoStore.setState((state) => ({...state, ai: {...state.ai, copilot: {enabled: false}}}));

        useCodeWorkflowHeaderStore
            .getState()
            .setCodeWorkflowHeaderState({onCopilotClick: vi.fn(), onSaveClick: () => {}});

        renderActions();

        expect(screen.queryByRole('button', {name: 'Open Copilot panel'})).not.toBeInTheDocument();
    });

    it('shows no Copilot button when the editor offers no Copilot', () => {
        useCodeWorkflowHeaderStore.getState().setCodeWorkflowHeaderState({onSaveClick: () => {}});

        renderActions();

        expect(screen.queryByRole('button', {name: 'Open Copilot panel'})).not.toBeInTheDocument();
    });
});
