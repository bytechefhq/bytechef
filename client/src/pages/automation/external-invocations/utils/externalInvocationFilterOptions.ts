import {ComboBoxItemType} from '@/components/ComboBox/ComboBox';
import {PlatformType} from '@/shared/middleware/graphql';

export const ANY_FILTER_OPTION = {label: 'Any', value: ''};

export const EXTERNAL_INVOCATION_STATUS_OPTIONS = [
    ANY_FILTER_OPTION,
    {label: 'Success', value: 'SUCCESS'},
    {label: 'Error', value: 'ERROR'},
    {label: 'Connection required', value: 'CONNECTION_REQUIRED'},
    {label: 'Timeout', value: 'TIMEOUT'},
    {label: 'Approval required', value: 'APPROVAL_REQUIRED'},
    {label: 'Approval denied', value: 'APPROVAL_DENIED'},
    {label: 'Suspended', value: 'SUSPENDED'},
];

export const EXTERNAL_INVOCATION_SOURCE_OPTIONS: Record<PlatformType, Array<ComboBoxItemType>> = {
    [PlatformType.Automation]: [
        {label: 'MCP Servers', value: 'MCP_SERVER'},
        {label: 'A2A Servers', value: 'A2A_SERVER'},
        {label: 'App (Action)', value: 'APP_ACTION'},
        {label: 'App (Agent)', value: 'APP_AGENT'},
        {label: 'App (API)', value: 'APP_API'},
        {label: 'App (Data table)', value: 'APP_DATA_TABLE'},
        {label: 'App (Tool)', value: 'APP_TOOL'},
        {label: 'App (Proxy)', value: 'APP_PROXY'},
        {label: 'App (Workflow)', value: 'APP_WORKFLOW'},
    ],
    [PlatformType.Embedded]: [
        {label: 'MCP Servers', value: 'MCP_SERVER'},
        {label: 'API (Action)', value: 'API_ACTION'},
        {label: 'API (Tool)', value: 'API_TOOL'},
        {label: 'API (Trigger)', value: 'API_TRIGGER'},
    ],
};
