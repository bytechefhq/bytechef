import '@/styles/index.css';

import '../shared/mcpApp.css';
import McpAppWidgetRoot from '../shared/McpAppWidgetRoot';
import {isFixtureMode} from '../shared/isFixtureMode';
import {renderMcpApp} from '../shared/renderMcpApp';
import AiAgentView from './AiAgentView';
import {AiAgentDataI, extractAiAgentData} from './extractAiAgentData';
import {SAMPLE_AI_AGENT} from './fixtures/sampleAiAgent';

renderMcpApp(
    <McpAppWidgetRoot<AiAgentDataI>
        appName="ByteChef AI Agent Viewer"
        appTitle="AI Agent"
        extractData={extractAiAgentData}
        fixtureData={SAMPLE_AI_AGENT}
        fixtureMode={isFixtureMode()}
        renderData={(data) => <AiAgentView data={data} />}
        waitingMessage="Waiting for an AI agent…"
    />
);
