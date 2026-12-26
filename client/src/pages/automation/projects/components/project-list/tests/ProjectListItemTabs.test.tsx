import ProjectListItemTabs, {
    ProjectListItemTabType,
} from '@/pages/automation/projects/components/project-list/ProjectListItemTabs';
import {render, screen} from '@/shared/util/test-utils';
import userEvent from '@testing-library/user-event';
import {describe, expect, it, vi} from 'vitest';

const renderProjectListItemTabs = (activeTab: ProjectListItemTabType, onTabChange = vi.fn()) =>
    render(
        <ProjectListItemTabs
            actions={<button>New Workflow</button>}
            activeTab={activeTab}
            agentCount={2}
            agentsContent={<div>Agents content</div>}
            dataSyncCount={0}
            dataSyncsContent={<div>Data Syncs content</div>}
            deploymentsContent={<div>Deployments content</div>}
            onTabChange={onTabChange}
            workflowCount={3}
            workflowsContent={<div>Workflows content</div>}
        />
    );

describe('ProjectListItemTabs', () => {
    it('shows the content of the active tab', () => {
        renderProjectListItemTabs('workflows');

        expect(screen.getByRole('tab', {name: 'Workflows (3)'})).toHaveAttribute('aria-selected', 'true');
        expect(screen.getByText('Workflows content')).toBeInTheDocument();
        expect(screen.queryByText('Deployments content')).not.toBeInTheDocument();
    });

    it('shows the deployments content when deployments is active', () => {
        renderProjectListItemTabs('deployments');

        expect(screen.getByRole('tab', {name: 'Deployments'})).toHaveAttribute('aria-selected', 'true');
        expect(screen.getByText('Deployments content')).toBeInTheDocument();
        expect(screen.queryByText('Workflows content')).not.toBeInTheDocument();
    });

    it('shows the agents content when agents is active', () => {
        renderProjectListItemTabs('agents');

        expect(screen.getByRole('tab', {name: 'Agents (2) Beta'})).toHaveAttribute('aria-selected', 'true');
        expect(screen.getByText('Agents content')).toBeInTheDocument();
        expect(screen.queryByText('Workflows content')).not.toBeInTheDocument();
    });

    it('reports the selected tab', async () => {
        const onTabChange = vi.fn();

        renderProjectListItemTabs('workflows', onTabChange);

        await userEvent.click(screen.getByRole('tab', {name: 'Deployments'}));

        expect(onTabChange).toHaveBeenCalledWith('deployments');
    });

    it('renders the actions next to the tabs', () => {
        renderProjectListItemTabs('workflows');

        expect(screen.getByRole('button', {name: 'New Workflow'})).toBeInTheDocument();
    });

    it('shows the Apps tab with its count and content when the project has an app count', async () => {
        const onTabChange = vi.fn();

        render(
            <ProjectListItemTabs
                activeTab="apps"
                appCount={2}
                appsContent={<div>Apps content</div>}
                deploymentsContent={<div>Deployments content</div>}
                onTabChange={onTabChange}
                workflowsContent={<div>Workflows content</div>}
            />
        );

        expect(screen.getByRole('tab', {name: 'Apps (2)'})).toHaveAttribute('aria-selected', 'true');
        expect(screen.getByText('Apps content')).toBeInTheDocument();
    });

    it('has no Apps tab without an app count, as in Community Edition', () => {
        renderProjectListItemTabs('workflows');

        expect(screen.queryByRole('tab', {name: /Apps/})).not.toBeInTheDocument();
    });
});
