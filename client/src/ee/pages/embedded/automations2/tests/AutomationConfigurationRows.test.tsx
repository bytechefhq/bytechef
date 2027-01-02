import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {AutomationProjectConfigurationsQuery} from '@/shared/middleware/graphql';
import {render, resetAll, screen, userEvent, windowResizeObserver, within} from '@/shared/util/test-utils';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import AutomationConfigurationRows from '../components/AutomationConfigurationRows';

const mocks = vi.hoisted(() => ({
    enableConfigurationMutate: vi.fn(),
}));

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<typeof import('@/shared/middleware/graphql')>()),
    useAutomationProjectConfigurationDeleteImpactQuery: () => ({data: undefined, isError: false}),
    useDeleteAutomationProjectConfigurationMutation: () => ({isPending: false, mutate: vi.fn()}),
    useEnableAutomationProjectConfigurationMutation: () => ({
        isPending: false,
        mutate: mocks.enableConfigurationMutate,
    }),
    useEnableAutomationProjectConfigurationWorkflowMutation: () => ({isPending: false, mutate: vi.fn()}),
    useEnvironmentsQuery: () => ({data: {environments: []}}),
}));

vi.mock('@/ee/pages/embedded/shared/OpenAutomationButton', () => ({
    default: () => null,
}));

vi.mock('@/shared/components/workflow/WorkflowTriggerAndComponentsRow', () => ({
    default: () => null,
}));

type AutomationProjectConfigurationType =
    AutomationProjectConfigurationsQuery['automationProjectConfigurations'][number];

const buildWorkflow = (label: string, enabled: boolean): AutomationProjectConfigurationType['workflows'][number] => ({
    awaitedInputLabels: [],
    enabled,
    label,
    lastExecutionDate: null,
    providedConnections: null,
    providedInputs: null,
    workflowId: `id-${label}`,
    workflowUuid: `uuid-${label}`,
});

const configuration: AutomationProjectConfigurationType = {
    automationHubVisible: true,
    connectedUserCount: 0,
    enabled: true,
    environmentId: '0',
    id: '1',
    lastExecutionDate: null,
    lastModifiedDate: null,
    name: 'Standard',
    permissionExpression: null,
    projectId: '10',
    projectVersion: 2,
    workflows: [buildWorkflow('Mailer', true), buildWorkflow('Archiver', false)],
};

const project = {
    categoryId: null,
    codeWorkflowDraftPublishable: null,
    codeWorkflowLanguage: null,
    codeWorkflowProject: false,
    configurationCount: 1,
    description: null,
    id: '10',
    lastPublishedDate: null,
    lastPublishedVersion: 2,
    name: 'Mail Project',
    permissionExpression: null,
    published: true,
    tagIds: [],
    unpublishedChanges: false,
    version: 3,
    workflowTemplates: [],
};

const renderRows = ({
    configurations = [configuration],
    lastPublishedVersion = 2,
    onEdit = vi.fn(),
    onUpdateVersion = vi.fn(),
}: {
    configurations?: AutomationProjectConfigurationType[];
    lastPublishedVersion?: number;
    onEdit?: () => void;
    onUpdateVersion?: () => void;
} = {}) =>
    render(
        <TooltipProvider>
            <AutomationConfigurationRows
                configurations={configurations}
                onEdit={onEdit}
                onUpdateVersion={onUpdateVersion}
                project={{...project, lastPublishedVersion}}
            />
        </TooltipProvider>
    );

describe('AutomationConfigurationRows', () => {
    beforeEach(() => {
        windowResizeObserver();
    });

    afterEach(() => {
        resetAll();
    });

    it('shows the version, the enabled workflows and the last run of a configuration', () => {
        renderRows({configurations: [{...configuration, lastExecutionDate: '2026-10-01T10:15:00Z'}]});

        const list = screen.getByRole('list', {name: 'Configurations'});

        expect(within(list).getByText('Standard')).toBeInTheDocument();
        expect(within(list).getByText('1 of 2 workflows')).toBeInTheDocument();
        expect(within(list).getByText('V2')).toBeInTheDocument();
        expect(within(list).getByText('Oct 1, 2026')).toBeInTheDocument();
    });

    it('opens every configuration and lets each one close', async () => {
        const user = userEvent.setup();

        renderRows({
            configurations: [
                configuration,
                {...configuration, id: '2', name: 'Premium', workflows: [buildWorkflow('Reporter', true)]},
            ],
        });

        expect(screen.getByRole('button', {name: 'Mailer'})).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Reporter'})).toBeInTheDocument();

        await user.click(screen.getByText('Standard'));

        expect(screen.queryByRole('button', {name: 'Mailer'})).not.toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Reporter'})).toBeInTheDocument();

        await user.click(screen.getByRole('button', {name: 'Toggle Standard'}));

        expect(screen.getByRole('button', {name: 'Mailer'})).toBeInTheDocument();
    });

    it('does not offer to expand a configuration without workflows', () => {
        renderRows({configurations: [{...configuration, workflows: []}]});

        expect(screen.getByText('0 workflows')).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Toggle Standard'})).not.toBeInTheDocument();
    });

    it('updates to the latest published version from the row', async () => {
        const onUpdateVersion = vi.fn();

        renderRows({lastPublishedVersion: 3, onUpdateVersion});

        await userEvent.setup().click(screen.getByRole('button', {name: 'Update Standard to V3'}));

        expect(onUpdateVersion).toHaveBeenCalledWith(configuration);
    });

    it('does not offer an update when the configuration uses the latest published version', () => {
        renderRows();

        expect(screen.queryByRole('button', {name: /^Update Standard/})).not.toBeInTheDocument();
    });

    it('marks a configuration that is hidden from the hub', () => {
        renderRows({configurations: [{...configuration, automationHubVisible: false}]});

        expect(screen.getByText('Hidden from hub')).toBeInTheDocument();
    });

    it('toggles and edits the configuration without closing its workflows', async () => {
        const user = userEvent.setup();

        const onEdit = vi.fn();

        renderRows({onEdit});

        await user.click(screen.getByRole('switch', {name: 'Enable Configuration'}));

        expect(mocks.enableConfigurationMutate.mock.calls[0][0]).toEqual({enable: false, id: '1'});

        await user.click(screen.getByRole('button', {name: 'Configuration Actions'}));
        await user.click(await screen.findByRole('menuitem', {name: 'Edit Configuration'}));

        expect(onEdit).toHaveBeenCalledWith(configuration);
        expect(screen.getByRole('button', {name: 'Mailer'})).toBeInTheDocument();
    });
});
