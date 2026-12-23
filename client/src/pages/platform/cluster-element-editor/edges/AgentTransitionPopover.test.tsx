import {fireEvent, render, screen} from '@testing-library/react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

import AgentTransitionPopover from './AgentTransitionPopover';

const {saveAgentTransitionsMock} = vi.hoisted(() => ({saveAgentTransitionsMock: vi.fn()}));

vi.mock('../../workflow-editor/providers/workflowEditorProvider', () => ({
    useWorkflowEditor: () => ({updateWorkflowMutation: {}}),
}));

vi.mock('../utils/agentTransitions', () => ({
    deleteAgentTransition: vi.fn(),
    saveAgentTransitions: saveAgentTransitionsMock,
}));

const TRANSITION = {condition: '=critic.score < 7', from: 'critic', to: 'writer'};

function changeCondition(value: string) {
    render(
        <AgentTransitionPopover
            agentTransition={{clusterRootId: 'springAgent_1', graphName: 'graph_1', index: 0, transition: TRANSITION}}
            onClose={vi.fn()}
        />
    );

    const conditionField = screen.getByLabelText('Condition');

    fireEvent.change(conditionField, {target: {value}});
    fireEvent.blur(conditionField);
}

describe('AgentTransitionPopover', () => {
    beforeEach(() => {
        saveAgentTransitionsMock.mockClear();
    });

    it('saves a condition with one equals sign when the user types one too', () => {
        changeCondition('=critic.score < 9');

        const {mutate} = saveAgentTransitionsMock.mock.calls[0][0];

        expect(mutate([TRANSITION])).toEqual([{...TRANSITION, condition: '=critic.score < 9'}]);
    });

    it('does not save a condition that is the same', () => {
        changeCondition('=critic.score < 7');

        expect(saveAgentTransitionsMock).not.toHaveBeenCalled();
    });
});
