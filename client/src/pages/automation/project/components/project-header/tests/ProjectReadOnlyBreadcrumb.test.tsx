import ProjectReadOnlyBreadcrumb from '@/pages/automation/project/components/project-header/components/ProjectReadOnlyBreadcrumb';
import {ProjectStatus} from '@/shared/middleware/automation/configuration';
import {render, screen} from '@/shared/util/test-utils';
import {expect, it} from 'vitest';

const mockProject = {
    id: 1,
    lastProjectVersion: 2,
    lastStatus: ProjectStatus.Draft,
    name: 'Graph',
    projectWorkflowIds: [11],
    workspaceId: 1,
};

it('shows the project, its version and the item as plain text', () => {
    render(<ProjectReadOnlyBreadcrumb itemLabel="graph1" project={mockProject} />);

    const listItems = screen.getAllByRole('listitem');

    expect(listItems).toHaveLength(2);
    expect(listItems[0]).toHaveTextContent('GraphV2DRAFT');
    expect(listItems[1]).toHaveTextContent('graph1');
    expect(screen.getByRole('navigation')).toHaveAttribute('title', 'Graph / graph1');
    expect(screen.queryByRole('link')).not.toBeInTheDocument();
    expect(screen.queryByRole('button')).not.toBeInTheDocument();
});

it('shows only the item until the project is loaded', () => {
    render(<ProjectReadOnlyBreadcrumb itemLabel="graph1" />);

    expect(screen.getAllByRole('listitem')).toHaveLength(1);
    expect(screen.getByRole('navigation')).toHaveTextContent('graph1');
});
