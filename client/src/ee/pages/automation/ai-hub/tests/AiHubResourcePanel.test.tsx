import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import AiHubResourcePanel from '@/ee/pages/automation/ai-hub/AiHubResourcePanel';
import {type ResourcePickerSelectionType} from '@/ee/pages/automation/ai-hub/resource-picker/ResourcePickerMenu';
import {AI_HUB_RESOURCE_KINDS} from '@/ee/pages/automation/ai-hub/resources/aiHubResources';
import {aiHubTabsStore} from '@/ee/pages/automation/ai-hub/stores/useAiHubTabsStore';
import {environmentStore} from '@/shared/stores/useEnvironmentStore';
import {useSourceDraftStore} from '@/shared/stores/useSourceDraftStore';
import {act, fireEvent, render, screen} from '@testing-library/react';
import {ReactNode} from 'react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

vi.mock('@/ee/pages/automation/ai-hub/AiHubAiAgentViewer', () => ({
    default: ({aiAgentId}: {aiAgentId: string}) => <div data-testid="ai-agent-viewer">{`ai-agent:${aiAgentId}`}</div>,
}));

vi.mock('@/ee/pages/automation/ai-hub/AiHubWorkflowViewer', () => ({
    default: ({projectWorkflowId}: {projectWorkflowId: number}) => (
        <div data-testid="workflow-viewer">{`workflow:${projectWorkflowId}`}</div>
    ),
}));

const hoisted = vi.hoisted(() => ({
    codeWorkflowDetailProps: {current: null as Record<string, unknown> | null},
    customComponentDetailProps: {
        current: null as {
            customComponentId?: string;
            onCustomComponentIdChange?: (customComponentId: string) => void;
        } | null,
    },
    pickerProps: {
        current: null as {onSelect: (selection: ResourcePickerSelectionType) => void; workspaceId: number} | null,
    },
}));

vi.mock('@/ee/pages/automation/ai-hub/resource-picker/ResourcePickerMenu', () => ({
    default: (props: {
        onSelect: (selection: ResourcePickerSelectionType) => void;
        trigger: ReactNode;
        workspaceId: number;
    }) => {
        hoisted.pickerProps.current = props;

        return <div data-testid="resource-picker-menu">{props.trigger}</div>;
    },
}));

vi.mock('@/ee/pages/automation/ai-hub/resources/AiHubResourceViewer', () => ({
    default: ({tab}: {tab: {kind: string; resourceId: string}}) => (
        <div data-testid="resource-viewer">{`${tab.kind}:${tab.resourceId}`}</div>
    ),
}));

vi.mock('@/ee/pages/settings/platform/custom-components/CustomComponentDetail', () => ({
    default: (props: {customComponentId?: string; onCustomComponentIdChange?: (customComponentId: string) => void}) => {
        hoisted.customComponentDetailProps.current = props;

        return <div data-testid="custom-component-detail">{`custom-component:${props.customComponentId}`}</div>;
    },
}));

vi.mock('@/pages/platform/code-workflow/ProjectCodeWorkflowDetail', () => ({
    default: (props: Record<string, unknown>) => {
        hoisted.codeWorkflowDetailProps.current = props;

        return <div data-testid="code-workflow-detail">{`code-workflow:${String(props.projectId)}`}</div>;
    },
}));

vi.mock('@/pages/automation/stores/useWorkspaceStore', () => ({
    useWorkspaceStore: vi.fn((selector: (state: {currentWorkspaceId: number}) => unknown) =>
        selector({currentWorkspaceId: 7})
    ),
}));

vi.mock('@/shared/queries/automation/projects.queries', () => ({
    ProjectKeys: {projects: ['projects']},
    useGetProjectQuery: () => ({data: undefined}),
}));

const workflowTab = (projectId: string, name: string, projectWorkflowId: number) => ({
    id: `tab-${projectId}`,
    kind: 'workflow' as const,
    name,
    projectId,
    projectWorkflowId,
    workflowId: `wf-${projectId}`,
});

const renderPanel = () =>
    render(
        <TooltipProvider>
            <AiHubResourcePanel />
        </TooltipProvider>
    );

describe('AiHubResourcePanel', () => {
    beforeEach(() => {
        environmentStore.setState({currentEnvironmentId: 0});
        useSourceDraftStore.getState().reset();

        aiHubTabsStore.setState({
            activeChatId: undefined,
            activeTabId: undefined,
            openTabs: [],
            rightPanelOpen: true,
            snapshotsByChatId: {},
        });
    });

    it('renders the active workflow tab body', () => {
        aiHubTabsStore.setState({
            activeTabId: 'tab-2',
            openTabs: [workflowTab('1', 'Invoices', 11), workflowTab('2', 'Leads', 22)],
        });

        renderPanel();

        expect(screen.getByTestId('workflow-viewer')).toHaveTextContent('workflow:22');
    });

    it.each(AI_HUB_RESOURCE_KINDS)('opens a picked %s in its own tab', (kind) => {
        renderPanel();

        act(() => hoisted.pickerProps.current?.onSelect({id: '9', kind, name: 'Orders'}));

        expect(aiHubTabsStore.getState().openTabs[0]).toMatchObject({kind, name: 'Orders', resourceId: '9'});
        expect(screen.getByTestId('resource-viewer')).toHaveTextContent(`${kind}:9`);
        expect(screen.getByRole('button', {name: 'Close Orders'})).toBeInTheDocument();
    });

    it('keeps an open file mounted while another tab is active so typed text is not lost', () => {
        aiHubTabsStore.setState({
            activeTabId: 'tab-2',
            openTabs: [
                {id: 'tab-file', kind: 'file', name: 'report.md', resourceId: '3'},
                workflowTab('2', 'Leads', 22),
            ],
        });

        renderPanel();

        expect(screen.getByTestId('resource-viewer')).toHaveTextContent('file:3');
        expect(screen.getByTestId('workflow-viewer')).toBeInTheDocument();
    });

    describe('app tab', () => {
        const appTab = (id: string, resourceId: string) => ({
            id,
            kind: 'byteChefApp' as const,
            name: `App ${resourceId}`,
            resourceId,
        });

        const getViewer = (resourceId: string) => screen.queryByText(`byteChefApp:${resourceId}`);

        it('starts when it is first shown and keeps running hidden until it is closed', () => {
            aiHubTabsStore.setState({
                activeTabId: 'tab-2',
                openTabs: [appTab('tab-app', '5'), workflowTab('2', 'Leads', 22)],
            });

            renderPanel();

            expect(getViewer('5')).toBeNull();

            fireEvent.click(screen.getByRole('button', {name: 'App 5'}));

            const viewer = getViewer('5');

            expect(viewer?.parentElement).not.toHaveClass('hidden');

            fireEvent.click(screen.getByRole('button', {name: 'Leads'}));

            expect(getViewer('5')).toBe(viewer);
            expect(viewer?.parentElement).toHaveClass('hidden');
            expect(screen.getByTestId('workflow-viewer')).toBeInTheDocument();

            fireEvent.click(screen.getByRole('button', {name: 'App 5'}));

            expect(getViewer('5')).toBe(viewer);

            fireEvent.click(screen.getByRole('button', {name: 'Leads'}));
            fireEvent.click(screen.getByRole('button', {name: 'Close App 5'}));

            expect(getViewer('5')).toBeNull();
        });

        it('stops with its chat and waits to be shown again', () => {
            aiHubTabsStore.setState({
                activeChatId: 1,
                activeTabId: 'tab-app',
                openTabs: [appTab('tab-app', '5'), workflowTab('2', 'Leads', 22)],
            });

            renderPanel();

            fireEvent.click(screen.getByRole('button', {name: 'Leads'}));

            expect(getViewer('5')).not.toBeNull();

            act(() => aiHubTabsStore.getState().setActiveChatId(2));

            expect(getViewer('5')).toBeNull();

            act(() => aiHubTabsStore.getState().setActiveChatId(1));

            expect(getViewer('5')).toBeNull();
        });

        it('keeps running when the first message gives its chat an id', () => {
            aiHubTabsStore.setState({activeTabId: 'tab-app', openTabs: [appTab('tab-app', '5')]});

            renderPanel();

            const viewer = getViewer('5');

            act(() => aiHubTabsStore.getState().setActiveChatId(1));

            expect(getViewer('5')).toBe(viewer);
        });

        it('stops when the environment changes', () => {
            aiHubTabsStore.setState({
                activeTabId: 'tab-app',
                openTabs: [appTab('tab-app', '5'), workflowTab('2', 'Leads', 22)],
            });

            renderPanel();

            fireEvent.click(screen.getByRole('button', {name: 'Leads'}));

            expect(getViewer('5')).not.toBeNull();

            act(() => environmentStore.setState({currentEnvironmentId: 2}));

            expect(getViewer('5')).toBeNull();
        });

        it('does not keep a tab of another kind mounted', () => {
            aiHubTabsStore.setState({
                activeTabId: 'tab-project',
                openTabs: [
                    {id: 'tab-project', kind: 'project', name: 'Shop', resourceId: '3'},
                    workflowTab('2', 'Leads', 22),
                ],
            });

            renderPanel();

            expect(screen.getByText('project:3')).toBeInTheDocument();

            fireEvent.click(screen.getByRole('button', {name: 'Leads'}));

            expect(screen.queryByText('project:3')).toBeNull();
        });
    });

    it('renders the code workflow editor with its own header so its Save button shows', () => {
        aiHubTabsStore.setState({
            activeTabId: 'tab-cw',
            openTabs: [
                {id: 'tab-cw', kind: 'codeWorkflow', language: 'JAVASCRIPT', name: 'My Code Workflow', projectId: '11'},
            ],
        });

        renderPanel();

        expect(screen.getByTestId('code-workflow-detail')).toHaveTextContent('code-workflow:11');
        expect(hoisted.codeWorkflowDetailProps.current).not.toHaveProperty('headerless');
    });

    it('points the custom component tab at the draft a save created', () => {
        aiHubTabsStore.setState({
            activeTabId: 'tab-cc',
            openTabs: [{customComponentId: 'cc-1', id: 'tab-cc', kind: 'customComponent', name: 'My Component'}],
        });

        renderPanel();

        expect(screen.getByTestId('custom-component-detail')).toHaveTextContent('custom-component:cc-1');

        act(() => {
            hoisted.customComponentDetailProps.current?.onCustomComponentIdChange?.('cc-2');
        });

        expect(aiHubTabsStore.getState().openTabs[0]).toMatchObject({customComponentId: 'cc-2', id: 'tab-cc'});
        expect(aiHubTabsStore.getState().activeTabId).toBe('tab-cc');
        expect(screen.getByTestId('custom-component-detail')).toHaveTextContent('custom-component:cc-2');
    });

    it('keeps the unsaved editors mounted while another tab is active', () => {
        aiHubTabsStore.setState({
            activeTabId: 'tab-cw',
            openTabs: [
                {id: 'tab-cw', kind: 'codeWorkflow', language: 'JAVASCRIPT', name: 'My Code Workflow', projectId: '11'},
                {customComponentId: 'cc-1', id: 'tab-cc', kind: 'customComponent', name: 'My Component'},
                workflowTab('2', 'Leads', 22),
            ],
        });

        renderPanel();

        const codeWorkflowDetail = screen.getByTestId('code-workflow-detail');
        const customComponentDetail = screen.getByTestId('custom-component-detail');

        expect(codeWorkflowDetail.parentElement).not.toHaveClass('hidden');
        expect(customComponentDetail.parentElement).toHaveClass('hidden');

        fireEvent.click(screen.getByRole('button', {name: 'Leads'}));

        expect(screen.getByTestId('workflow-viewer')).toHaveTextContent('workflow:22');
        expect(screen.getByTestId('code-workflow-detail')).toBe(codeWorkflowDetail);
        expect(codeWorkflowDetail.parentElement).toHaveClass('hidden');

        fireEvent.click(screen.getByRole('button', {name: 'My Component'}));

        expect(screen.queryByTestId('workflow-viewer')).not.toBeInTheDocument();
        expect(screen.getByTestId('custom-component-detail')).toBe(customComponentDetail);
        expect(customComponentDetail.parentElement).not.toHaveClass('hidden');
    });

    it('activates a tab from its label', () => {
        aiHubTabsStore.setState({
            activeTabId: 'tab-2',
            openTabs: [workflowTab('1', 'Invoices', 11), workflowTab('2', 'Leads', 22)],
        });

        renderPanel();

        fireEvent.click(screen.getByRole('button', {name: 'Invoices'}));

        expect(aiHubTabsStore.getState().activeTabId).toBe('tab-1');
        expect(screen.getByTestId('workflow-viewer')).toHaveTextContent('workflow:11');
    });

    it('closes a tab', () => {
        aiHubTabsStore.setState({activeTabId: 'tab-1', openTabs: [workflowTab('1', 'Invoices', 11)]});

        renderPanel();

        fireEvent.click(screen.getByRole('button', {name: 'Close Invoices'}));

        expect(aiHubTabsStore.getState().openTabs).toHaveLength(0);
        expect(
            screen.getByText(
                'Workflows, AI Agents, data tables, deployments, executions, files and other resources you or Basil open appear here.'
            )
        ).toBeInTheDocument();
    });

    it('hides the panel from its close control', () => {
        renderPanel();

        fireEvent.click(screen.getByRole('button', {name: 'Close resource panel'}));

        expect(aiHubTabsStore.getState().rightPanelOpen).toBe(false);
    });

    it('shows a type icon on a workflow tab', () => {
        aiHubTabsStore.setState({
            activeTabId: 'tab-1',
            openTabs: [workflowTab('1', 'Invoices', 11)],
        });

        renderPanel();

        const tabButton = screen.getByRole('button', {name: 'Invoices'});

        expect(tabButton.querySelector('svg.lucide-workflow')).not.toBeNull();
    });

    it('shows the plain right-panel icon on its close control', () => {
        renderPanel();

        const closeButton = screen.getByRole('button', {name: 'Close resource panel'});

        expect(closeButton.querySelector('svg.lucide-panel-right')).not.toBeNull();
        expect(closeButton.querySelector('svg.lucide-panel-right-close')).toBeNull();
    });

    it('opens a workflow picked from the resource picker as the active tab', () => {
        aiHubTabsStore.setState({activeTabId: 'tab-1', openTabs: [workflowTab('1', 'Invoices', 11)]});

        renderPanel();

        expect(screen.getByRole('button', {name: 'Open a resource'})).toBeInTheDocument();
        expect(hoisted.pickerProps.current?.workspaceId).toBe(7);

        act(() => {
            hoisted.pickerProps.current?.onSelect({
                id: 'wf-2',
                kind: 'workflow',
                name: 'Leads',
                projectId: '2',
                projectWorkflowId: 22,
            });
        });

        const {activeTabId, openTabs} = aiHubTabsStore.getState();

        expect(openTabs).toHaveLength(2);
        expect(openTabs.find((tab) => tab.id === activeTabId)).toMatchObject({
            name: 'Leads',
            projectId: '2',
            projectWorkflowId: 22,
            workflowId: 'wf-2',
        });
        expect(screen.getByTestId('workflow-viewer')).toHaveTextContent('workflow:22');
    });

    it('opens an AI Agent picked from the resource picker as the active tab', () => {
        renderPanel();

        act(() => {
            hoisted.pickerProps.current?.onSelect({id: 'agent-1', kind: 'aiAgent', name: 'Support Agent'});
        });

        const {activeTabId, openTabs} = aiHubTabsStore.getState();

        expect(openTabs).toHaveLength(1);
        expect(openTabs.find((tab) => tab.id === activeTabId)).toMatchObject({
            aiAgentId: 'agent-1',
            kind: 'aiAgent',
            name: 'Support Agent',
        });
        expect(screen.getByTestId('ai-agent-viewer')).toHaveTextContent('ai-agent:agent-1');
    });

    it('shows the open resource control when no tab is open', () => {
        renderPanel();

        expect(screen.getByRole('button', {name: 'Open a resource'})).toBeInTheDocument();
    });

    it('scrolls the active tab into view so it is never left clipped', () => {
        const scrolledElements: Element[] = [];

        const scrollIntoViewSpy = vi.spyOn(Element.prototype, 'scrollIntoView').mockImplementation(function (
            this: Element
        ) {
            scrolledElements.push(this);
        });

        aiHubTabsStore.setState({
            activeTabId: 'tab-2',
            openTabs: [workflowTab('1', 'Invoices', 11), workflowTab('2', 'Leads', 22)],
        });

        renderPanel();

        expect(scrollIntoViewSpy).toHaveBeenCalledWith({block: 'nearest', inline: 'nearest'});
        expect(scrolledElements).toHaveLength(1);
        expect(scrolledElements[0]!.textContent).toContain('Leads');

        scrollIntoViewSpy.mockRestore();
    });

    it('does not scroll when there is no active tab', () => {
        const scrollIntoViewSpy = vi.spyOn(Element.prototype, 'scrollIntoView').mockImplementation(() => {});

        renderPanel();

        expect(scrollIntoViewSpy).not.toHaveBeenCalled();

        scrollIntoViewSpy.mockRestore();
    });

    it('asks before closing a code tab with unsaved code, and keeps it when the user keeps editing', () => {
        aiHubTabsStore.setState({
            activeTabId: 'tab-cw',
            openTabs: [
                {id: 'tab-cw', kind: 'codeWorkflow', language: 'JAVASCRIPT', name: 'My Code Workflow', projectId: '11'},
            ],
        });
        useSourceDraftStore.getState().setDraft('codeWorkflow:11', {baseSource: 'saved', content: 'unsaved'});

        renderPanel();

        fireEvent.click(screen.getByRole('button', {name: 'Close My Code Workflow'}));

        expect(screen.getByText('Discard code changes?')).toBeInTheDocument();

        fireEvent.click(screen.getByRole('button', {name: 'Keep editing'}));

        expect(aiHubTabsStore.getState().openTabs).toHaveLength(1);
        expect(useSourceDraftStore.getState().drafts['codeWorkflow:11']).toBeDefined();
    });

    it('closes a custom component tab and drops its unsaved code when the user discards it', () => {
        aiHubTabsStore.setState({
            activeTabId: 'tab-cc',
            openTabs: [{customComponentId: 'cc-1', id: 'tab-cc', kind: 'customComponent', name: 'My Component'}],
        });
        useSourceDraftStore.getState().setDraft('customComponent:cc-1', {content: 'unsaved'});

        renderPanel();

        fireEvent.click(screen.getByRole('button', {name: 'Close My Component'}));
        fireEvent.click(screen.getByRole('button', {name: 'Close & discard'}));

        expect(aiHubTabsStore.getState().openTabs).toHaveLength(0);
        expect(useSourceDraftStore.getState().drafts).toEqual({});
    });

    it('asks before closing a file tab with unsaved text', () => {
        aiHubTabsStore.setState({
            activeTabId: 'tab-file',
            openTabs: [{id: 'tab-file', kind: 'file', name: 'report.md', resourceId: '3'}],
        });
        useSourceDraftStore.getState().setDraft('assetFile:3', {baseSource: 'saved', content: 'unsaved'});

        renderPanel();

        fireEvent.click(screen.getByRole('button', {name: 'Close report.md'}));

        expect(screen.getByText('Discard file changes?')).toBeInTheDocument();
        expect(aiHubTabsStore.getState().openTabs).toHaveLength(1);

        fireEvent.click(screen.getByRole('button', {name: 'Close & discard'}));

        expect(aiHubTabsStore.getState().openTabs).toHaveLength(0);
        expect(useSourceDraftStore.getState().drafts).toEqual({});
    });

    it('closes a code tab without asking when nothing is unsaved', () => {
        aiHubTabsStore.setState({
            activeTabId: 'tab-cw',
            openTabs: [
                {id: 'tab-cw', kind: 'codeWorkflow', language: 'JAVASCRIPT', name: 'My Code Workflow', projectId: '11'},
            ],
        });

        renderPanel();

        fireEvent.click(screen.getByRole('button', {name: 'Close My Code Workflow'}));

        expect(screen.queryByText('Discard code changes?')).not.toBeInTheDocument();
        expect(aiHubTabsStore.getState().openTabs).toHaveLength(0);
    });

    it("keeps the editors' unsaved code when the chat is switched away and back", () => {
        aiHubTabsStore.setState({
            activeChatId: 1,
            activeTabId: 'tab-cw',
            openTabs: [
                {id: 'tab-cw', kind: 'codeWorkflow', language: 'JAVASCRIPT', name: 'My Code Workflow', projectId: '11'},
            ],
        });

        renderPanel();

        expect(hoisted.codeWorkflowDetailProps.current).toMatchObject({keepUnsavedDraft: true, projectId: '11'});

        act(() => {
            aiHubTabsStore.getState().setActiveChatId(2);
        });

        expect(screen.queryByTestId('code-workflow-detail')).not.toBeInTheDocument();

        act(() => {
            aiHubTabsStore.getState().setActiveChatId(1);
        });

        expect(screen.getByTestId('code-workflow-detail')).toHaveTextContent('code-workflow:11');
        expect(hoisted.codeWorkflowDetailProps.current).toMatchObject({keepUnsavedDraft: true});
    });
});
