import ExternalInvocationsDropdownMenu from '@/pages/automation/external-invocations/components/ExternalInvocationsDropdownMenu';
import {SOURCES_WITHOUT_JOB_VIEW} from '@/pages/automation/external-invocations/components/ExternalInvocationsTable';
import {
    type ExternalInvocationLogItemType,
    targetLabel,
} from '@/pages/automation/external-invocations/utils/externalInvocationLabels';
import formatExecutionDuration from '@/shared/components/workflow-executions2/formatExecutionDuration';

import {type ExternalInvocationListItemI} from './externalInvocationListColumns';

interface GetExternalInvocationListItemsProps {
    externalInvocationLogs: ExternalInvocationLogItemType[];
    getServerLabel: (externalInvocationLog: ExternalInvocationLogItemType) => string;
    onShowDetails: (externalInvocationLog: ExternalInvocationLogItemType) => void;
    onViewJob?: (jobId: number) => void;
}

export const getExternalInvocationListItems = ({
    externalInvocationLogs,
    getServerLabel,
    onShowDetails,
    onViewJob,
}: GetExternalInvocationListItemsProps): ExternalInvocationListItemI[] =>
    externalInvocationLogs.map((externalInvocationLog) => {
        const jobId = externalInvocationLog.jobId;

        const viewable =
            onViewJob != null && jobId != null && !SOURCES_WITHOUT_JOB_VIEW.includes(externalInvocationLog.source);

        const createdDate =
            externalInvocationLog.createdDate != null ? new Date(Number(externalInvocationLog.createdDate)) : undefined;

        const target = targetLabel(externalInvocationLog);

        return {
            connectedUser: externalInvocationLog.externalUserId || externalInvocationLog.connectedUserId || '—',
            createdDate,
            duration: createdDate
                ? formatExecutionDuration({
                      endDate: new Date(createdDate.getTime() + externalInvocationLog.durationMs),
                      startDate: createdDate,
                  })
                : undefined,
            externalInvocationLog,
            id: String(externalInvocationLog.id),
            menu:
                viewable && onViewJob ? (
                    <ExternalInvocationsDropdownMenu
                        jobId={externalInvocationLog.jobId}
                        onViewJob={onViewJob}
                        status={externalInvocationLog.status}
                    />
                ) : undefined,
            name: externalInvocationLog.invocationName || target,
            onSelect: () => (viewable && onViewJob ? onViewJob(Number(jobId)) : onShowDetails(externalInvocationLog)),
            serverLabel: getServerLabel(externalInvocationLog),
            status: externalInvocationLog.status,
            target,
        };
    });
