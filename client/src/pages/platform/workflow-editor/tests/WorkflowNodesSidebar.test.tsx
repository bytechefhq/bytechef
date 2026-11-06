import {render, resetAll, windowResizeObserver} from '@/shared/util/test-utils';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import WorkflowNodesSidebar from '../components/WorkflowNodesSidebar';

const hoisted = vi.hoisted(() => ({
    applicationInfo: {ai: {knowledgeBase: {enabled: false}}, assetFile: {enabled: true}},
    lastWorkflowNodesTabsProps: {} as Record<string, unknown>,
    mockFilterResult: {
        componentsWithActions: [
            {actionsCount: 7, name: 'assetFile', triggersCount: 0, version: 1},
            {actionsCount: 3, name: 'gmail', triggersCount: 1, version: 1},
        ],
        filter: '',
        isSearchFetching: false,
        setFilter: vi.fn(),
        trimmedFilter: '',
    },
}));

vi.mock('../hooks/useFilteredComponentDefinitions', () => ({
    useFilteredComponentDefinitions: () => hoisted.mockFilterResult,
}));

vi.mock('@/shared/stores/useFeatureFlagsStore', () => ({
    useFeatureFlagsStore: () => () => false,
}));

vi.mock('@/shared/stores/useApplicationInfoStore', () => ({
    useApplicationInfoStore: (selector: (state: typeof hoisted.applicationInfo) => unknown) =>
        selector(hoisted.applicationInfo),
}));

vi.mock('../components/workflow-nodes-tabs/WorkflowNodesTabs', () => ({
    default: (props: Record<string, unknown>) => {
        hoisted.lastWorkflowNodesTabsProps = props;

        return <div data-testid="workflow-nodes-tabs">Tabs</div>;
    },
}));

const actionComponentNames = () =>
    (hoisted.lastWorkflowNodesTabsProps.actionComponentDefinitions as Array<{name: string}>).map(
        (componentDefinition) => componentDefinition.name
    );

const renderWorkflowNodesSidebar = () =>
    render(
        <WorkflowNodesSidebar
            data={{
                componentDefinitions: [{actionsCount: 3, name: 'gmail', triggersCount: 1, version: 1}],
                taskDispatcherDefinitions: [],
            }}
            visible
        />
    );

describe('WorkflowNodesSidebar', () => {
    beforeEach(() => {
        windowResizeObserver();

        hoisted.applicationInfo.assetFile.enabled = true;
        hoisted.lastWorkflowNodesTabsProps = {};
        hoisted.mockFilterResult.filter = '';
        hoisted.mockFilterResult.isSearchFetching = false;
        hoisted.mockFilterResult.trimmedFilter = '';
    });

    afterEach(() => {
        resetAll();
    });

    it('should show search match counts in tabs while searching', () => {
        hoisted.mockFilterResult.filter = 'gmail';
        hoisted.mockFilterResult.trimmedFilter = 'gmail';

        renderWorkflowNodesSidebar();

        expect(hoisted.lastWorkflowNodesTabsProps.showSearchMatchCounts).toBe(true);
    });

    it('should not show search match counts in tabs while search results are loading', () => {
        hoisted.mockFilterResult.filter = 'gmail';
        hoisted.mockFilterResult.isSearchFetching = true;
        hoisted.mockFilterResult.trimmedFilter = 'gmail';

        renderWorkflowNodesSidebar();

        expect(hoisted.lastWorkflowNodesTabsProps.showSearchMatchCounts).toBe(false);
    });

    it('should not show search match counts in tabs when not searching', () => {
        renderWorkflowNodesSidebar();

        expect(hoisted.lastWorkflowNodesTabsProps.showSearchMatchCounts).toBe(false);
    });

    it('should list the Asset File component while asset files are enabled', () => {
        renderWorkflowNodesSidebar();

        expect(actionComponentNames()).toContain('assetFile');
    });

    it('should hide the Asset File component when asset files are disabled', () => {
        hoisted.applicationInfo.assetFile.enabled = false;

        renderWorkflowNodesSidebar();

        expect(actionComponentNames()).toEqual(['gmail']);
    });
});
