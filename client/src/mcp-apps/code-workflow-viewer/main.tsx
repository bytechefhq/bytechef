import '@/styles/index.css';

import '../shared/mcpApp.css';
import CodeView, {CodeDataI} from '../shared/CodeView';
import McpAppWidgetRoot from '../shared/McpAppWidgetRoot';
import {extractSourceData} from '../shared/extractSourceData';
import {isFixtureMode} from '../shared/isFixtureMode';
import {renderMcpApp} from '../shared/renderMcpApp';
import {SAMPLE_CODE_WORKFLOW} from './fixtures/sampleCodeWorkflow';

renderMcpApp(
    <McpAppWidgetRoot<CodeDataI>
        appName="ByteChef Code Workflow Viewer"
        appTitle="Code Workflow"
        extractData={extractSourceData}
        fixtureData={SAMPLE_CODE_WORKFLOW}
        fixtureMode={isFixtureMode()}
        renderData={(data) => <CodeView data={data} />}
        waitingMessage="Waiting for source…"
    />
);
