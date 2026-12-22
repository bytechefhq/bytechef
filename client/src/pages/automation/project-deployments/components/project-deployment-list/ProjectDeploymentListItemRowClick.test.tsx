import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {Collapsible} from '@/components/ui/collapsible';
import {ProjectDeployment} from '@/shared/middleware/automation/configuration';
import {render, resetAll, screen, userEvent, waitFor, windowResizeObserver} from '@/shared/util/test-utils';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import ProjectDeploymentListItem from './ProjectDeploymentListItem';

const hoisted = vi.hoisted(() => ({
    appInstances: [] as unknown[],
    error: null as Error | null,
    useProjectDeploymentAppsMock: vi.fn(),
}));

vi.mock('@/pages/automation/apps/hooks/useProjectDeploymentApps', () => ({
    default: (projectDeployment: unknown, enabled: boolean) => {
        hoisted.useProjectDeploymentAppsMock(projectDeployment, enabled);

        return {appInstances: enabled ? hoisted.appInstances : [], error: enabled ? hoisted.error : null};
    },
}));

vi.mock('@/shared/hooks/useHasWorkspaceScope', () => ({
    useHasWorkspaceScope: () => true,
}));

vi.mock('@/shared/mutations/automation/projectDeployments.mutations', () => ({
    useDeleteProjectDeploymentMutation: () => ({isPending: false, mutate: vi.fn()}),
    useEnableProjectDeploymentMutation: () => ({isPending: false, mutate: vi.fn()}),
}));

vi.mock('@/shared/mutations/automation/projectDeploymentTags.mutations', () => ({
    useUpdateProjectDeploymentTagsMutation: () => ({mutate: vi.fn()}),
}));

vi.mock('@/shared/hooks/useAnalytics', () => ({
    useAnalytics: () => ({captureProjectDeploymentEnabled: vi.fn()}),
}));

const projectDeployment: ProjectDeployment = {
    enabled: true,
    environmentId: 0,
    id: 42,
    name: 'My Project Deployment',
    projectDeploymentWorkflows: [{enabled: true, workflowId: 'workflow-1'}],
    projectId: 7,
    projectVersion: 1,
    tags: [],
};

const renderItem = (renderedProjectDeployment: ProjectDeployment = projectDeployment) =>
    render(
        <TooltipProvider>
            <Collapsible>
                <ProjectDeploymentListItem projectDeployment={renderedProjectDeployment} />
            </Collapsible>
        </TooltipProvider>
    );

// The real menu and the real Collapsible render here: the sibling ProjectDeploymentListItem.test.tsx mocks both, so it
// cannot tell whether a click inside the portaled menu reaches the row. The keyboard opens the menu, because a pointer
// click on the trigger bubbles to the row in jsdom, which has no hit testing and ignores the body pointer-events lock.
const openMenu = async () => {
    renderItem();

    screen
        .getAllByRole('button')
        .find((button) => button.getAttribute('aria-haspopup') === 'menu')!
        .focus();

    await userEvent.keyboard('{ArrowDown}');
};

const getWorkflowsTrigger = () => screen.getByRole('button', {hidden: true, name: /workflow/});

describe('ProjectDeploymentListItem row click', () => {
    beforeEach(() => {
        hoisted.appInstances = [];
        hoisted.error = null;

        windowResizeObserver();
    });

    afterEach(() => {
        resetAll();
        vi.clearAllMocks();
    });

    it('should expand the workflows when the row is clicked', async () => {
        renderItem();

        await userEvent.click(screen.getByText('My Project Deployment'));

        await waitFor(() => expect(getWorkflowsTrigger()).toHaveAttribute('aria-expanded', 'true'));
    });

    it('should keep the workflows collapsed when a menu row is clicked', async () => {
        await openMenu();

        expect(getWorkflowsTrigger()).toHaveAttribute('aria-expanded', 'false');

        await userEvent.click(screen.getByRole('menuitem', {name: 'Delete'}));

        expect(getWorkflowsTrigger()).toHaveAttribute('aria-expanded', 'false');
    });

    it('should keep the workflows collapsed when the menu itself is clicked', async () => {
        await openMenu();

        await userEvent.click(screen.getByRole('menu'));

        expect(getWorkflowsTrigger()).toHaveAttribute('aria-expanded', 'false');
    });

    it('should expand a deployment that has only apps', async () => {
        hoisted.appInstances = [{id: '11'}];

        renderItem({...projectDeployment, projectDeploymentWorkflows: []});

        expect(screen.getByRole('button', {name: 'Toggle deployment'})).toBeInTheDocument();

        await userEvent.click(screen.getByText('My Project Deployment'));

        await waitFor(() => expect(getWorkflowsTrigger()).toHaveAttribute('aria-expanded', 'true'));
    });

    it('should expand a deployment without workflows whose apps could not be loaded', () => {
        hoisted.error = new Error('Not available');

        renderItem({...projectDeployment, projectDeploymentWorkflows: []});

        expect(screen.getByRole('button', {name: 'Toggle deployment'})).toBeInTheDocument();
    });

    it('should not ask for the apps of a deployment that has workflows', () => {
        renderItem();

        expect(hoisted.useProjectDeploymentAppsMock).toHaveBeenCalledWith(projectDeployment, false);
    });

    it('should not offer to expand a deployment without workflows and apps, nor expand it on a row click', async () => {
        renderItem({...projectDeployment, projectDeploymentWorkflows: []});

        expect(screen.queryByRole('button', {name: 'Toggle deployment'})).not.toBeInTheDocument();

        await userEvent.click(screen.getByText('My Project Deployment'));

        expect(getWorkflowsTrigger()).toHaveAttribute('aria-expanded', 'false');
    });
});
