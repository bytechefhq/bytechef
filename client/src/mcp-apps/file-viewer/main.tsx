import '@/styles/index.css';

import '../shared/mcpApp.css';
import McpAppWidgetRoot from '../shared/McpAppWidgetRoot';
import {isFixtureMode} from '../shared/isFixtureMode';
import {renderMcpApp} from '../shared/renderMcpApp';
import CodeView from './CodeView';
import {FileDataI, extractFileData} from './extractFileData';
import {SAMPLE_FILE} from './fixtures/sampleFile';

renderMcpApp(
    <McpAppWidgetRoot<FileDataI>
        appName="ByteChef File Viewer"
        appTitle="File"
        extractData={extractFileData}
        fixtureData={SAMPLE_FILE}
        fixtureMode={isFixtureMode()}
        renderData={(data) => <CodeView data={data} />}
        waitingMessage="Waiting for a file…"
    />
);
