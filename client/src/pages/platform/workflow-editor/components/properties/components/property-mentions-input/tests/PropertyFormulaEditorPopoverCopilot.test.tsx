vi.mock('@/pages/platform/workflow-editor/utils/saveProperty', () => ({
    default: vi.fn(),
}));

vi.mock(
    '@/pages/platform/workflow-editor/components/properties/components/property-copilot/PropertyCopilotButton',
    () => ({
        default: (props: CopilotButtonPropsType) => {
            copilotButtonProps = props;

            return <button aria-label="Ask copilot" type="button" />;
        },
    })
);

import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {workflowEditorProviderTestValue} from '@/pages/platform/workflow-editor/providers/tests/workflowEditorProviderTestValue';
import {WorkflowEditorProvider} from '@/pages/platform/workflow-editor/providers/workflowEditorProvider';
import useWorkflowDataStore from '@/pages/platform/workflow-editor/stores/useWorkflowDataStore';
import useWorkflowNodeDetailsPanelStore from '@/pages/platform/workflow-editor/stores/useWorkflowNodeDetailsPanelStore';
import saveProperty from '@/pages/platform/workflow-editor/utils/saveProperty';
import {PropertyCopilotMode} from '@/shared/middleware/graphql-types';
import {render} from '@/shared/util/test-utils';
import {act, fireEvent, screen, waitFor} from '@testing-library/react';
import {Editor} from '@tiptap/react';
import {type Mock, beforeEach, describe, expect, it, vi} from 'vitest';

import PropertyMentionsInput from '../PropertyMentionsInput';

type CopilotButtonPropsType = {
    dynamic: boolean;
    getCurrentValue: () => string;
    mode: PropertyCopilotMode;
    onApply: (value: string) => void;
    propertyPath: string;
    propertyType?: string;
    workflowNodeName: string;
};

let copilotButtonProps: CopilotButtonPropsType | undefined;

const WAIT_OPTIONS = {interval: 5, timeout: 5000};

const setCurrentNode = (clusterElementType?: string) =>
    useWorkflowNodeDetailsPanelStore.setState({
        currentNode: {clusterElementType, name: 'test_1', workflowNodeName: 'test_1'},
        pillTarget: null,
    } as unknown as Partial<ReturnType<typeof useWorkflowNodeDetailsPanelStore.getState>>);

const renderFormulaInput = async () => {
    const result = render(
        <TooltipProvider>
            <WorkflowEditorProvider value={workflowEditorProviderTestValue as never}>
                <div data-property-copilot-panel="">
                    <textarea aria-label="Copilot prompt" />
                </div>

                <button type="button">Canvas</button>

                <PropertyMentionsInput
                    controlType="TEXT"
                    isFormulaMode
                    label="Body"
                    path="parameters.body"
                    setIsFormulaMode={() => {}}
                    showInputTypeSwitchButton
                    type="STRING"
                    value=""
                />
            </WorkflowEditorProvider>
        </TooltipProvider>
    );

    await waitFor(
        () => expect(screen.getByRole('button', {name: 'Open formula editor'})).toBeInTheDocument(),
        WAIT_OPTIONS
    );

    fireEvent.click(screen.getByRole('button', {name: 'Open formula editor'}));

    await waitFor(() => expect(getPopover()?.querySelector('.ProseMirror')).not.toBeNull(), WAIT_OPTIONS);

    return result;
};

const getPopover = () => document.querySelector('[data-slot="popover-content"]');

const getPopoverEditor = () => (getPopover()!.querySelector('.ProseMirror') as HTMLElement & {editor: Editor}).editor;

describe('Copilot in the formula editor popover', () => {
    beforeEach(() => {
        copilotButtonProps = undefined;

        (saveProperty as unknown as Mock).mockReset();

        useWorkflowDataStore.setState({
            workflow: {id: 'wf-formula-copilot', nodeNames: []},
        } as unknown as Partial<ReturnType<typeof useWorkflowDataStore.getState>>);
    });

    it('asks for a formula and writes the result into the expanded editor', async () => {
        setCurrentNode();

        await renderFormulaInput();

        expect(getPopover()!.querySelector('[aria-label="Ask copilot"]')).not.toBeNull();
        expect(copilotButtonProps).toEqual(
            expect.objectContaining({
                dynamic: true,
                mode: PropertyCopilotMode.Formula,
                propertyPath: 'parameters.body',
                propertyType: 'STRING',
                workflowNodeName: 'test_1',
            })
        );
        expect(copilotButtonProps!.getCurrentValue()).toBe('');

        act(() => copilotButtonProps!.onApply('=1 + 2'));

        await waitFor(() => expect(getPopoverEditor().getText()).toBe('1 + 2'), WAIT_OPTIONS);

        expect(copilotButtonProps!.getCurrentValue()).toBe('=1 + 2');
    });

    it('stays open while the Copilot panel is used and closes once focus moves elsewhere', async () => {
        setCurrentNode();

        await renderFormulaInput();

        act(() => {
            screen.getByRole('textbox', {name: 'Copilot prompt'}).focus();
        });

        expect(getPopover()).not.toBeNull();

        act(() => {
            screen.getByRole('button', {name: 'Canvas'}).focus();
        });

        await waitFor(() => expect(getPopover()).toBeNull(), WAIT_OPTIONS);
    });

    it('is not offered on AI Agent tool fields', async () => {
        setCurrentNode('tools');

        await renderFormulaInput();

        expect(getPopover()!.querySelector('[aria-label="Ask copilot"]')).toBeNull();
    });
});
