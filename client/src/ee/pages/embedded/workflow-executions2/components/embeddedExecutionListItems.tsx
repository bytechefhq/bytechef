import {SourceCell, getVersion} from '@/ee/pages/embedded/workflow-executions/components/AnyWorkflowExecutionsTable';
import EmbeddedWorkflowExecutionConnectedUser from '@/ee/pages/embedded/workflow-executions/components/EmbeddedWorkflowExecutionConnectedUser';
import EmbeddedWorkflowExecutionIntegration from '@/ee/pages/embedded/workflow-executions/components/EmbeddedWorkflowExecutionIntegration';
import EmbeddedWorkflowExecutionsDropdownMenu from '@/ee/pages/embedded/workflow-executions/components/EmbeddedWorkflowExecutionsDropdownMenu';
import useEmbeddedWorkflowExecutionSheetStore from '@/ee/pages/embedded/workflow-executions/stores/useWorkflowExecutionSheetStore';
import {type AnyWorkflowExecutionRowI} from '@/ee/pages/embedded/workflow-executions/utils/anyWorkflowExecutions';
import {
    WorkflowExecutionsSource,
    type WorkflowExecutionsSourceType,
} from '@/ee/pages/embedded/workflow-executions/utils/workflowExecutionsSources';
import {WorkflowExecution as EmbeddedWorkflowExecution} from '@/ee/shared/middleware/embedded/workflow/execution';
import useAutomationExecutionSheetStore from '@/pages/automation/workflow-executions/stores/useWorkflowExecutionSheetStore';
import {getProjectVersion} from '@/pages/automation/workflow-executions/utils/workflowExecutionsTable';
import {type ExecutionListItemI} from '@/shared/components/workflow-executions2/executionListColumns';
import formatExecutionDuration from '@/shared/components/workflow-executions2/formatExecutionDuration';
import {WorkflowExecution as AutomationExecution} from '@/shared/middleware/automation/workflow/execution';
import {type ReactNode, useMemo} from 'react';

export type EmbeddedExecutionRowType = AnyWorkflowExecutionRowI | AutomationExecution | EmbeddedWorkflowExecution;

interface EmbeddedExecutionRowViewI {
    context: ReactNode;
    detail: ReactNode;
    key: string;
    open: () => void;
    version?: string;
}

interface UseEmbeddedExecutionListItemsProps {
    executions: EmbeddedExecutionRowType[];
    source: WorkflowExecutionsSourceType;
}

export const getEmbeddedExecutionColumnLabels = (source: WorkflowExecutionsSourceType) => {
    if (source === WorkflowExecutionsSource.Automations) {
        return {contextLabel: 'Project', detailLabel: 'Connected user'};
    }

    if (source === WorkflowExecutionsSource.Integrations) {
        return {contextLabel: 'Integration', detailLabel: 'Connected user'};
    }

    return {contextLabel: 'Source', detailLabel: 'Connected user'};
};

export const useEmbeddedExecutionListItems = ({executions, source}: UseEmbeddedExecutionListItemsProps) => {
    const setAutomationExecutionId = useAutomationExecutionSheetStore((state) => state.setWorkflowExecutionId);
    const setAutomationExecutionSheetOpen = useAutomationExecutionSheetStore(
        (state) => state.setWorkflowExecutionSheetOpen
    );
    const setEmbeddedWorkflowExecutionId = useEmbeddedWorkflowExecutionSheetStore(
        (state) => state.setWorkflowExecutionId
    );
    const setEmbeddedWorkflowExecutionSheetOpen = useEmbeddedWorkflowExecutionSheetStore(
        (state) => state.setWorkflowExecutionSheetOpen
    );

    return useMemo(() => {
        const openAutomationExecution = (automationExecution: AutomationExecution) => {
            if (automationExecution.id == null) {
                return;
            }

            setEmbeddedWorkflowExecutionSheetOpen(false);
            setAutomationExecutionId(automationExecution.id, automationExecution.job ? 'JOB' : 'TRIGGER_EXECUTION');
            setAutomationExecutionSheetOpen(true);
        };

        const openIntegrationExecution = (integrationExecution: EmbeddedWorkflowExecution) => {
            if (integrationExecution.id == null) {
                return;
            }

            setAutomationExecutionSheetOpen(false);
            setEmbeddedWorkflowExecutionId(integrationExecution.id);
            setEmbeddedWorkflowExecutionSheetOpen(true);
        };

        const getAutomationView = (
            automationExecution: AutomationExecution,
            index: number
        ): EmbeddedExecutionRowViewI => {
            const projectVersion = getProjectVersion(automationExecution);

            return {
                context: automationExecution.project?.name,
                detail: (
                    <EmbeddedWorkflowExecutionConnectedUser connectedUserId={automationExecution.connectedUserId} />
                ),
                key: `automation_${automationExecution.id ?? index}`,
                open: () => openAutomationExecution(automationExecution),
                version: projectVersion != null ? `V${projectVersion}` : undefined,
            };
        };

        const getIntegrationView = (
            integrationExecution: EmbeddedWorkflowExecution,
            index: number
        ): EmbeddedExecutionRowViewI => {
            const integrationVersion = integrationExecution.integrationInstanceConfiguration?.integrationVersion;

            return {
                context: (
                    <EmbeddedWorkflowExecutionIntegration
                        componentName={integrationExecution.integration?.componentName}
                    />
                ),
                detail: (
                    <EmbeddedWorkflowExecutionConnectedUser
                        connectedUserId={integrationExecution.integrationInstance?.connectedUserId}
                    />
                ),
                key: `integration_${integrationExecution.id ?? index}`,
                open: () => openIntegrationExecution(integrationExecution),
                version: integrationVersion != null ? `V${integrationVersion}` : undefined,
            };
        };

        const getAnyView = (anyExecution: AnyWorkflowExecutionRowI, index: number): EmbeddedExecutionRowViewI => {
            const view = anyExecution.automationExecution
                ? getAutomationView(anyExecution.automationExecution, index)
                : getIntegrationView(
                      anyExecution.integrationWorkflowExecution ?? ({} as EmbeddedWorkflowExecution),
                      index
                  );

            return {
                ...view,
                context: <SourceCell row={anyExecution} />,
                version: getVersion(anyExecution) || undefined,
            };
        };

        return executions.map((execution, index): ExecutionListItemI => {
            let view: EmbeddedExecutionRowViewI;

            if (source === WorkflowExecutionsSource.Any) {
                view = getAnyView(execution as AnyWorkflowExecutionRowI, index);
            } else if (source === WorkflowExecutionsSource.Automations) {
                view = getAutomationView(execution as AutomationExecution, index);
            } else {
                view = getIntegrationView(execution as EmbeddedWorkflowExecution, index);
            }

            const timedExecution = execution.job ?? execution.triggerExecution;

            return {
                context: view.context,
                detail: view.detail,
                duration: formatExecutionDuration(timedExecution),
                id: view.key,
                menu: (
                    <EmbeddedWorkflowExecutionsDropdownMenu
                        jobId={execution.job?.id}
                        jobStatus={execution.job?.status}
                        onView={view.open}
                    />
                ),
                name: execution.workflow?.label,
                onSelect: view.open,
                startDate: timedExecution?.startDate,
                status: timedExecution?.status || '',
                version: view.version,
            };
        });
    }, [
        executions,
        setAutomationExecutionId,
        setAutomationExecutionSheetOpen,
        setEmbeddedWorkflowExecutionId,
        setEmbeddedWorkflowExecutionSheetOpen,
        source,
    ]);
};
