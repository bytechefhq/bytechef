import useWorkflowNodeDetailsPanelStore from '@/pages/platform/workflow-editor/stores/useWorkflowNodeDetailsPanelStore';
import {applicationInfoStore} from '@/shared/stores/useApplicationInfoStore';
import {render, screen} from '@/shared/util/test-utils';
import {afterEach, beforeEach, describe, expect, it} from 'vitest';

import PropertyScriptCodeEditorDialogRightPanelConnectionsDelivery from '../PropertyScriptCodeEditorDialogRightPanelConnectionsDelivery';

const setTaskRunnerType = (taskRunnerType?: string) => {
    useWorkflowNodeDetailsPanelStore.setState({
        currentNode: {
            componentName: 'script',
            label: 'Script',
            name: 'script_1',
            parameters: taskRunnerType ? {taskRunner: {type: taskRunnerType}} : {},
            workflowNodeName: 'script_1',
        },
    } as unknown as Parameters<typeof useWorkflowNodeDetailsPanelStore.setState>[0]);
};

const setInjectConnections = (injectConnections: boolean) => {
    applicationInfoStore.setState({script: {injectConnections}});
};

describe('PropertyScriptCodeEditorDialogRightPanelConnectionsDelivery', () => {
    beforeEach(() => {
        setInjectConnections(true);
        setTaskRunnerType();
    });

    afterEach(() => {
        setInjectConnections(true);
        useWorkflowNodeDetailsPanelStore.setState({currentNode: undefined});
    });

    it('shows nothing for a shell script when the server passes connections', () => {
        const {container} = render(<PropertyScriptCodeEditorDialogRightPanelConnectionsDelivery language="shell" />);

        expect(container).toBeEmptyDOMElement();
    });

    it('shows nothing for a JavaScript script in an external runner when the server passes connections', () => {
        setTaskRunnerType('docker');

        const {container} = render(
            <PropertyScriptCodeEditorDialogRightPanelConnectionsDelivery language="javascript" />
        );

        expect(container).toBeEmptyDOMElement();
    });

    it('shows nothing for a script in the GraalVM task runner', () => {
        setTaskRunnerType('graalvm');

        const {container} = render(<PropertyScriptCodeEditorDialogRightPanelConnectionsDelivery language="python" />);

        expect(container).toBeEmptyDOMElement();
    });

    it('shows nothing for a script that leaves the task runner to its default', () => {
        const {container} = render(
            <PropertyScriptCodeEditorDialogRightPanelConnectionsDelivery language="javascript" />
        );

        expect(container).toBeEmptyDOMElement();
    });

    it('warns that a shell script gets no connections when the server does not inject them', () => {
        setInjectConnections(false);

        render(<PropertyScriptCodeEditorDialogRightPanelConnectionsDelivery language="shell" />);

        const alert = screen.getByRole('alert');

        expect(alert).toHaveTextContent('bytechef.script.inject-connections');
        expect(alert).not.toHaveTextContent('GraalVM');
    });

    it('warns about a script in a language GraalVM cannot run without offering GraalVM', () => {
        setInjectConnections(false);

        render(<PropertyScriptCodeEditorDialogRightPanelConnectionsDelivery language="ruby" />);

        const alert = screen.getByRole('alert');

        expect(alert).toHaveTextContent('bytechef.script.inject-connections');
        expect(alert).not.toHaveTextContent('GraalVM');
    });

    it('offers the GraalVM task runner as the way out for a JavaScript script', () => {
        setInjectConnections(false);
        setTaskRunnerType('process');

        render(<PropertyScriptCodeEditorDialogRightPanelConnectionsDelivery language="javascript" />);

        expect(screen.getByRole('alert')).toHaveTextContent('GraalVM task runner');
    });
});
