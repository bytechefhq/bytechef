vi.mock('@/pages/platform/workflow-editor/utils/saveProperty', () => ({default: vi.fn()}));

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
import Property from '@/pages/platform/workflow-editor/components/properties/Property';
import {workflowEditorProviderTestValue} from '@/pages/platform/workflow-editor/providers/tests/workflowEditorProviderTestValue';
import {WorkflowEditorProvider} from '@/pages/platform/workflow-editor/providers/workflowEditorProvider';
import useWorkflowDataStore from '@/pages/platform/workflow-editor/stores/useWorkflowDataStore';
import useWorkflowNodeDetailsPanelStore from '@/pages/platform/workflow-editor/stores/useWorkflowNodeDetailsPanelStore';
import {PropertyCopilotMode} from '@/shared/middleware/graphql-types';
import {PropertyAllType} from '@/shared/types';
import {render} from '@/shared/util/test-utils';
import {act, screen, waitFor} from '@testing-library/react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

type CopilotButtonPropsType = {
    dynamic: boolean;
    getCurrentValue: () => string;
    mode: PropertyCopilotMode;
    onApply: (value: string) => void;
    propertyPath: string;
    propertyType?: string;
};

let copilotButtonProps: CopilotButtonPropsType | undefined;

const countProperty = {
    controlType: 'INTEGER',
    expressionEnabled: true,
    label: 'Count',
    name: 'count',
    type: 'INTEGER',
} as PropertyAllType;

const renderCount = (value: unknown, clusterElementType?: string) => {
    useWorkflowNodeDetailsPanelStore.setState({
        currentNode: {clusterElementType, name: 'node_1', parameters: {count: value}, workflowNodeName: 'node_1'},
    } as unknown as Partial<ReturnType<typeof useWorkflowNodeDetailsPanelStore.getState>>);

    return render(
        <TooltipProvider>
            <WorkflowEditorProvider value={workflowEditorProviderTestValue as never}>
                <Property parameterValue={value} path="count" property={countProperty} />
            </WorkflowEditorProvider>
        </TooltipProvider>
    );
};

describe('Copilot button on plain value fields', () => {
    beforeEach(() => {
        copilotButtonProps = undefined;

        useWorkflowDataStore.setState({
            workflow: {id: 'wf-native-copilot', nodeNames: []},
        } as unknown as Partial<ReturnType<typeof useWorkflowDataStore.getState>>);
    });

    it('asks for a constant on a number field and writes the result into it', async () => {
        renderCount(undefined);

        await waitFor(() => expect(screen.getByLabelText('Ask copilot')).toBeInTheDocument());

        expect(copilotButtonProps).toEqual(
            expect.objectContaining({
                dynamic: false,
                mode: PropertyCopilotMode.Text,
                propertyPath: 'count',
                propertyType: 'INTEGER',
            })
        );
        expect(copilotButtonProps!.getCurrentValue()).toBe('');

        act(() => copilotButtonProps!.onApply('42'));

        await waitFor(() => expect(screen.getByRole('spinbutton')).toHaveValue(42));

        expect(copilotButtonProps!.getCurrentValue()).toBe('42');
    });

    it('is not offered on AI Agent tool fields', async () => {
        renderCount(5, 'tools');

        await waitFor(() => expect(screen.getByRole('spinbutton')).toBeInTheDocument());

        expect(screen.queryByLabelText('Ask copilot')).not.toBeInTheDocument();
    });
});
