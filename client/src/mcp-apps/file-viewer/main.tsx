import '@/styles/index.css';

import '../shared/mcpApp.css';
import CodeView, {CodeDataI} from '../shared/CodeView';
import McpAppWidgetRoot from '../shared/McpAppWidgetRoot';
import {isFixtureMode} from '../shared/isFixtureMode';
import {renderMcpApp} from '../shared/renderMcpApp';
import {extractFileData} from './extractFileData';
import {SAMPLE_FILE} from './fixtures/sampleFile';

renderMcpApp(
    <McpAppWidgetRoot<CodeDataI>
        appName="ByteChef File Viewer"
        appTitle="File"
        extractData={extractFileData}
        fixtureData={SAMPLE_FILE}
        fixtureMode={isFixtureMode()}
        renderData={(data) => <CodeView data={data} />}
        waitingMessage="Waiting for a file…"
    />
);
