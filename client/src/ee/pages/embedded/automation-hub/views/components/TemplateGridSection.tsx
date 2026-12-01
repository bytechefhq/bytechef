import {SetAutomationEnabledRequestI} from '@/ee/pages/embedded/automation-hub/mutations/automationHub.mutations';
import AutomationCard from '@/ee/pages/embedded/automation-hub/views/components/AutomationCard';
import TemplateCard from '@/ee/pages/embedded/automation-hub/views/components/TemplateCard';
import {
    AutomationProject,
    AutomationProjectWorkflowTemplate,
    ConnectedUserProjectWorkflow,
} from '@bytechef/embedded-api';
import {useMemo} from 'react';
import {twMerge} from 'tailwind-merge';

export type CatalogLayoutType = 'grid' | 'list';

export type CatalogFilterType = 'active' | 'all' | 'enabled';

interface TemplateGridSectionProps {
    activationDisabled?: boolean;
    automationsByTemplateId: Map<string, ConnectedUserProjectWorkflow>;
    filter: CatalogFilterType;
    layout: CatalogLayoutType;
    onDeleteAutomation: (workflowUuid: string) => Promise<unknown>;
    onDeprovisionReference: (workflowUuid: string) => Promise<unknown>;
    onSetEnabled: (request: SetAutomationEnabledRequestI) => Promise<unknown>;
    onSetMcpEnabled: (request: SetAutomationEnabledRequestI) => Promise<unknown>;
    onUseTemplate: (template: AutomationProjectWorkflowTemplate) => void;
    newWorkflowEnabled: boolean;
    projects: AutomationProject[];
    search: string;
    templateCopies: ConnectedUserProjectWorkflow[];
    unmatchedAutomations: ConnectedUserProjectWorkflow[];
}

const TemplateGridSection = ({
    activationDisabled,
    automationsByTemplateId,
    filter,
    layout,
    newWorkflowEnabled,
    onDeleteAutomation,
    onDeprovisionReference,
    onSetEnabled,
    onSetMcpEnabled,
    onUseTemplate,
    projects,
    search,
    templateCopies,
    unmatchedAutomations,
}: TemplateGridSectionProps) => {
    const normalizedSearch = useMemo(() => search.trim().toLowerCase(), [search]);

    const templates = useMemo(
        () =>
            projects.flatMap((project) =>
                (project.workflowTemplates || [])
                    .filter((template) => (template.label || '').toLowerCase().includes(normalizedSearch))
                    .filter((template) => {
                        const automation = automationsByTemplateId.get(template.id!);

                        if (filter === 'enabled') {
                            return !!automation?.enabled;
                        }

                        return filter === 'all' || !!automation;
                    })
            ),
        [automationsByTemplateId, filter, normalizedSearch, projects]
    );

    const automations = useMemo(
        () =>
            [...templateCopies, ...(newWorkflowEnabled ? unmatchedAutomations : [])]
                .filter((automation) => (automation.label || '').toLowerCase().includes(normalizedSearch))
                .filter((automation) => filter !== 'enabled' || !!automation.enabled),
        [filter, newWorkflowEnabled, normalizedSearch, templateCopies, unmatchedAutomations]
    );

    if (templates.length === 0 && automations.length === 0) {
        return (
            <div className="flex items-center justify-center py-10 text-center text-muted-foreground">
                No automations found.
            </div>
        );
    }

    return (
        <div
            className={twMerge('grid gap-4', layout === 'grid' && 'sm:grid-cols-2 lg:grid-cols-3')}
            data-layout={layout}
            data-testid="automations-catalog"
        >
            {templates.map((template) => (
                <TemplateCard
                    activationDisabled={activationDisabled}
                    automation={automationsByTemplateId.get(template.id!)}
                    key={template.id}
                    onDeleteAutomation={onDeleteAutomation}
                    onDeprovisionReference={onDeprovisionReference}
                    onSetEnabled={onSetEnabled}
                    onSetMcpEnabled={onSetMcpEnabled}
                    onUseTemplate={() => onUseTemplate(template)}
                    template={template}
                />
            ))}

            {automations.length > 0 && <h2 className="col-span-full mt-4 text-lg font-semibold">My Automations</h2>}

            {automations.map((automation) => (
                <AutomationCard
                    automation={automation}
                    key={automation.workflowUuid}
                    onDeleteAutomation={onDeleteAutomation}
                    onDeprovisionReference={onDeprovisionReference}
                    onSetEnabled={onSetEnabled}
                    onSetMcpEnabled={onSetMcpEnabled}
                />
            ))}
        </div>
    );
};

export default TemplateGridSection;
