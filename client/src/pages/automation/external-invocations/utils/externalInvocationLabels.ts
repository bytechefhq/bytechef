import {type BadgeStyleType} from '@/components/Badge/Badge';
import {formatDateTime} from '@/pages/automation/workflow-executions/utils/workflowExecutionsTable';
import {ExternalInvocationLogsQuery} from '@/shared/middleware/graphql';

export type ExternalInvocationLogItemType = ExternalInvocationLogsQuery['externalInvocationLogs']['content'][number];

export const SOURCE_LABELS: Record<string, string> = {
    A2A_SERVER: 'A2A',
    API_ACTION: 'API (Action)',
    API_TOOL: 'API (Tool)',
    API_TRIGGER: 'API (Trigger)',
    APP_ACTION: 'App (Action)',
    APP_AGENT: 'App (Agent)',
    APP_API: 'App (API)',
    APP_DATA_TABLE: 'App (Data table)',
    APP_PROXY: 'App (Proxy)',
    APP_TOOL: 'App (Tool)',
    APP_WORKFLOW: 'App (Workflow)',
    MCP_SERVER: 'MCP',
};

export const STATUS_STYLE_TYPES: Record<string, BadgeStyleType> = {
    APPROVAL_DENIED: 'warning-outline',
    ERROR: 'destructive-outline',
    RULE_BLOCKED: 'warning-outline',
    SUCCESS: 'success-outline',
    TIMEOUT: 'destructive-outline',
};

export const targetLabel = (externalInvocationLog: ExternalInvocationLogItemType): string => {
    if (externalInvocationLog.kind === 'WORKFLOW') {
        return externalInvocationLog.workflowName || externalInvocationLog.componentName || 'Workflow';
    }

    if (externalInvocationLog.source === 'APP_DATA_TABLE') {
        return externalInvocationLog.operationName || '—';
    }

    const componentName = externalInvocationLog.componentName || '—';

    return externalInvocationLog.operationName
        ? `${componentName} / ${externalInvocationLog.operationName}`
        : componentName;
};

export const formatCreatedDate = (createdDate: unknown): string => {
    if (createdDate == null) {
        return '';
    }

    return formatDateTime(new Date(Number(createdDate)));
};
