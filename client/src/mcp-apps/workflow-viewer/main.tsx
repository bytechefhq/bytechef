import '@/styles/index.css';

import '../shared/mcpApp.css';
import McpAppWidgetRoot from '../shared/McpAppWidgetRoot';
import {isFixtureMode} from '../shared/isFixtureMode';
import {renderMcpApp} from '../shared/renderMcpApp';
import WorkflowGraph from './WorkflowGraph';
import {WorkflowDefinitionI} from './buildWidgetGraph';
import {extractWorkflowDefinition} from './extractWorkflowDefinition';
import {SAMPLE_WORKFLOW_DEFINITION} from './fixtures/sampleWorkflow';

renderMcpApp(
    <McpAppWidgetRoot<WorkflowDefinitionI>
        appName="ByteChef Workflow Viewer"
        appTitle="Workflow"
        extractData={extractWorkflowDefinition}
        fixtureData={SAMPLE_WORKFLOW_DEFINITION}
        fixtureMode={isFixtureMode()}
        renderData={(workflowDefinition) => <WorkflowGraph workflowDefinition={workflowDefinition} />}
        waitingMessage="Waiting for a workflow…"
    />
);
