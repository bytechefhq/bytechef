import Button from '@/components/Button/Button';
import {Label} from '@/components/ui/label';
import {Textarea} from '@/components/ui/textarea';
import {Trash2Icon, XIcon} from 'lucide-react';
import {KeyboardEvent, useEffect, useId, useRef, useState} from 'react';

import {useWorkflowEditor} from '../../workflow-editor/providers/workflowEditorProvider';
import {GRAPH_TRANSITION_EDITOR_ATTRIBUTE} from '../../workflow-editor/utils/graph/graphTransitionDeleteKey';
import {updateTransition} from '../../workflow-editor/utils/graph/graphTransitionMutations';
import {deleteAgentTransition, saveAgentTransitions} from '../utils/agentTransitions';
import {AgentTransitionI, toConditionLabel} from '../utils/createAgentFlowEdges';

interface AgentTransitionPopoverProps {
    agentTransition: AgentTransitionI;
    onClose: () => void;
}

export default function AgentTransitionPopover({agentTransition, onClose}: AgentTransitionPopoverProps) {
    const {clusterRootId, graphName, index, transition} = agentTransition;

    const [conditionText, setConditionText] = useState(toConditionLabel(transition.condition));

    // The save takes a moment, so a second change is compared with what was saved last and not with the property
    const savedConditionRef = useRef(transition.condition);

    const {updateWorkflowMutation} = useWorkflowEditor();

    const conditionFieldId = useId();

    const saveCondition = () => {
        const trimmedCondition = toConditionLabel(conditionText);
        const condition = trimmedCondition ? `=${trimmedCondition}` : undefined;

        if (trimmedCondition === toConditionLabel(savedConditionRef.current)) {
            return;
        }

        const expectedTransition = {...transition, condition: savedConditionRef.current};

        savedConditionRef.current = condition;

        saveAgentTransitions({
            clusterRootId,
            graphName,
            mutate: (transitions) => updateTransition({expectedTransition, index, patch: {condition}, transitions}),
            updateWorkflowMutation,
        });
    };

    const handleConditionKeyDown = (event: KeyboardEvent<HTMLTextAreaElement>) => {
        if (event.key === 'Enter' && !event.shiftKey) {
            event.preventDefault();

            saveCondition();
        }
    };

    const handleDeleteClick = () =>
        deleteAgentTransition(
            {...agentTransition, transition: {...transition, condition: savedConditionRef.current}},
            updateWorkflowMutation
        );

    useEffect(() => {
        if (transition.condition !== savedConditionRef.current) {
            savedConditionRef.current = transition.condition;

            setConditionText(toConditionLabel(transition.condition));
        }
    }, [transition.condition]);

    return (
        <div
            {...{[GRAPH_TRANSITION_EDITOR_ATTRIBUTE]: ''}}
            aria-label={`Transition ${transition.from} to ${transition.to}`}
            className="w-80 space-y-3 rounded-md border border-stroke-neutral-secondary bg-background p-3 shadow-lg"
            role="group"
        >
            <div className="flex items-center justify-between gap-2">
                <span className="min-w-0 truncate text-sm font-medium">
                    {transition.from} &rarr; {transition.to}
                </span>

                <div className="flex shrink-0 items-center gap-1">
                    <Button
                        aria-label="Delete transition"
                        icon={<Trash2Icon />}
                        onClick={handleDeleteClick}
                        size="iconXs"
                        variant="destructiveGhost"
                    />

                    <Button aria-label="Close" icon={<XIcon />} onClick={onClose} size="iconXs" variant="ghost" />
                </div>
            </div>

            <fieldset className="space-y-1 border-0">
                <Label className="text-xs" htmlFor={conditionFieldId}>
                    Condition
                </Label>

                <Textarea
                    className="font-mono text-sm"
                    id={conditionFieldId}
                    onBlur={saveCondition}
                    onChange={(event) => setConditionText(event.target.value)}
                    onKeyDown={handleConditionKeyDown}
                    placeholder={`${transition.from}.score < 7`}
                    rows={2}
                    value={conditionText}
                />

                <p className="text-xs text-muted-foreground">
                    Without a condition, this way is taken when no other condition is met.
                </p>
            </fieldset>
        </div>
    );
}
