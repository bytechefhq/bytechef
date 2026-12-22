import {render, screen, userEvent} from '@/shared/util/test-utils';
import {expect, it, vi} from 'vitest';

import ProjectsComboBox from '../ProjectsComboBox';

vi.mock('@/pages/automation/stores/useWorkspaceStore', () => ({
    useWorkspaceStore: (selector: (state: {currentWorkspaceId: number}) => unknown) =>
        selector({currentWorkspaceId: 7}),
}));

vi.mock('@/shared/queries/automation/projects.queries', () => ({
    useGetWorkspaceProjectsQuery: () => ({
        data: [
            {id: 3, name: 'Billing'},
            {codeWorkflow: true, id: 4, name: 'Billing from code'},
        ],
    }),
}));

it('does not offer a code project as the target of a template', async () => {
    render(<ProjectsComboBox onChange={vi.fn()} />);

    await userEvent.click(screen.getByRole('combobox'));

    expect(await screen.findByRole('option', {name: 'Billing'})).toBeInTheDocument();
    expect(screen.queryByRole('option', {name: 'Billing from code'})).not.toBeInTheDocument();
});
