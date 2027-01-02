vi.mock('@/pages/platform/workflow-editor/utils/saveProperty', () => ({default: vi.fn()}));

import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {ClusterElementProvider} from '@/pages/platform/workflow-editor/components/properties/ClusterElementContext';
import Property from '@/pages/platform/workflow-editor/components/properties/Property';
import {workflowEditorProviderTestValue} from '@/pages/platform/workflow-editor/providers/tests/workflowEditorProviderTestValue';
import {WorkflowEditorProvider} from '@/pages/platform/workflow-editor/providers/workflowEditorProvider';
import useWorkflowDataStore from '@/pages/platform/workflow-editor/stores/useWorkflowDataStore';
import useWorkflowNodeDetailsPanelStore from '@/pages/platform/workflow-editor/stores/useWorkflowNodeDetailsPanelStore';
import {PropertyAllType} from '@/shared/types';
import {render} from '@/shared/util/test-utils';
import {screen} from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import {FormProvider, UseFormReturn, useForm} from 'react-hook-form';
import {beforeEach, describe, expect, it, vi} from 'vitest';

const ownerProperty = {
    controlType: 'TEXT',
    expressionEnabled: true,
    label: 'Owner',
    name: 'owner',
    type: 'STRING',
} as PropertyAllType;

const filterProperty = {
    controlType: 'OBJECT_BUILDER',
    label: 'Filter',
    name: 'filter',
    properties: [ownerProperty],
    type: 'OBJECT',
} as unknown as PropertyAllType;

const countProperty = {...ownerProperty, controlType: 'INTEGER', label: 'Count', name: 'count', type: 'INTEGER'};

let form: UseFormReturn<Record<string, unknown>>;

const Wrapper = ({
    callerOffered = true,
    defaultValues,
    property,
}: {
    callerOffered?: boolean;
    defaultValues: Record<string, unknown>;
    property: PropertyAllType;
}) => {
    form = useForm<Record<string, unknown>>({defaultValues});

    return (
        <TooltipProvider>
            <WorkflowEditorProvider value={workflowEditorProviderTestValue as never}>
                <ClusterElementProvider
                    value={{
                        callerOffered,
                        clusterElementName: 'getRecords',
                        componentName: 'dataTable',
                        componentVersion: 1,
                        inputParameters: {},
                    }}
                >
                    <FormProvider {...form}>
                        <Property
                            control={form.control as never}
                            controlPath="parameters"
                            formState={form.formState as never}
                            property={property}
                            toolsMode
                        />
                    </FormProvider>
                </ClusterElementProvider>
            </WorkflowEditorProvider>
        </TooltipProvider>
    );
};

describe('an input of a tool set to the person in the chat', () => {
    beforeEach(() => {
        useWorkflowDataStore.setState({
            workflow: {id: 'wf-caller', nodeNames: []},
        } as unknown as Partial<ReturnType<typeof useWorkflowDataStore.getState>>);

        useWorkflowNodeDetailsPanelStore.setState({currentNode: undefined, pillTarget: null});
    });

    it.each([
        ['at the top level', ownerProperty, {parameters: {owner: ''}}, 'parameters.owner'],
        ['inside an object', filterProperty, {parameters: {filter: {}}}, 'parameters.filter.owner'],
    ])('sets the login %s and clears it again', async (_case, property, defaultValues, path) => {
        const user = userEvent.setup({pointerEventsCheck: 0});

        render(<Wrapper defaultValues={defaultValues} property={property} />);

        await user.click(await screen.findByRole('button', {name: 'Set Owner to the person in the chat'}));
        await user.click(await screen.findByRole('menuitem', {name: 'Login'}));

        expect(await screen.findByText('Login of the person in the chat')).toBeInTheDocument();
        expect(form.getValues(path)).toBe('${__caller.login}');
        expect(document.body).not.toHaveTextContent('__caller');

        await user.click(screen.getByRole('button', {name: 'Set another value for Owner'}));

        expect(form.getValues(path)).toBe('');
        expect(await screen.findByRole('button', {name: 'Set Owner to the person in the chat'})).toBeInTheDocument();
    });

    it('shows a saved value', async () => {
        render(<Wrapper defaultValues={{parameters: {owner: '${__caller.id}'}}} property={ownerProperty} />);

        expect(await screen.findByText('ID of the person in the chat')).toBeInTheDocument();
    });

    it('offers only the ID for a number', async () => {
        const user = userEvent.setup({pointerEventsCheck: 0});

        render(<Wrapper defaultValues={{parameters: {}}} property={countProperty as PropertyAllType} />);

        await user.click(await screen.findByRole('button', {name: 'Set Count to the person in the chat'}));

        expect((await screen.findAllByRole('menuitem')).map((item) => item.textContent)).toEqual(['ID']);
    });

    it('is not offered elsewhere', async () => {
        render(<Wrapper callerOffered={false} defaultValues={{parameters: {}}} property={ownerProperty} />);

        await screen.findByRole('listitem', {name: 'owner property'});

        expect(screen.queryByRole('button', {name: /person in the chat/})).not.toBeInTheDocument();
    });
});
