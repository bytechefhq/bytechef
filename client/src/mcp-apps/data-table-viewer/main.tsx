import '@/styles/index.css';

import '../shared/mcpApp.css';
import McpAppWidgetRoot from '../shared/McpAppWidgetRoot';
import {isFixtureMode} from '../shared/isFixtureMode';
import {renderMcpApp} from '../shared/renderMcpApp';
import DataTableView from './DataTableView';
import {DataTableDataI, extractDataTableData} from './extractDataTableData';
import {SAMPLE_DATA_TABLE} from './fixtures/sampleDataTable';

renderMcpApp(
    <McpAppWidgetRoot<DataTableDataI>
        appName="ByteChef Data Table Viewer"
        appTitle="Data Table"
        extractData={extractDataTableData}
        fixtureData={SAMPLE_DATA_TABLE}
        fixtureMode={isFixtureMode()}
        renderData={(data) => <DataTableView data={data} />}
        waitingMessage="Waiting for a data table…"
    />
);
