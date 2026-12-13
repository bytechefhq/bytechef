import '@/styles/index.css';

import '../shared/mcpApp.css';
import McpAppWidgetRoot from '../shared/McpAppWidgetRoot';
import {isFixtureMode} from '../shared/isFixtureMode';
import {renderMcpApp} from '../shared/renderMcpApp';
import WorkflowExecutionView from './WorkflowExecutionView';
import {WorkflowExecutionDataI, extractWorkflowExecutionData} from './extractWorkflowExecutionData';
import {SAMPLE_WORKFLOW_EXECUTION} from './fixtures/sampleWorkflowExecution';

renderMcpApp(
    <McpAppWidgetRoot<WorkflowExecutionDataI>
        appName="ByteChef Workflow Execution Viewer"
        appTitle="Workflow Execution"
        extractData={extractWorkflowExecutionData}
        fixtureData={SAMPLE_WORKFLOW_EXECUTION}
        fixtureMode={isFixtureMode()}
        renderData={(data) => <WorkflowExecutionView data={data} />}
        waitingMessage="Waiting for a workflow execution…"
    />
);
