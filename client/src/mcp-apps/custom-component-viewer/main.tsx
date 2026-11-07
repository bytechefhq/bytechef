import '@/styles/index.css';

import '../shared/mcpApp.css';
import CodeView, {CodeDataI} from '../shared/CodeView';
import McpAppWidgetRoot from '../shared/McpAppWidgetRoot';
import {extractSourceData} from '../shared/extractSourceData';
import {isFixtureMode} from '../shared/isFixtureMode';
import {renderMcpApp} from '../shared/renderMcpApp';
import {SAMPLE_CUSTOM_COMPONENT} from './fixtures/sampleCustomComponent';

renderMcpApp(
    <McpAppWidgetRoot<CodeDataI>
        appName="ByteChef Custom Component Viewer"
        appTitle="Custom Component"
        extractData={extractSourceData}
        fixtureData={SAMPLE_CUSTOM_COMPONENT}
        fixtureMode={isFixtureMode()}
        renderData={(data) => <CodeView data={data} />}
        waitingMessage="Waiting for source…"
    />
);
