import ProjectAgentSkeleton from '@/pages/automation/project/components/ProjectAgentSkeleton';
import useProjectsLeftSidebarStore from '@/pages/automation/project/stores/useProjectsLeftSidebarStore';
import {render, screen} from '@testing-library/react';
import {beforeEach, describe, expect, it} from 'vitest';

describe('ProjectAgentSkeleton', () => {
    beforeEach(() => {
        useProjectsLeftSidebarStore.setState({projectLeftSidebarOpen: false});
    });

    it('shows the header, the agent form and the test panel', () => {
        render(<ProjectAgentSkeleton />);

        expect(screen.getByTestId('agent-detail-header-skeleton')).toBeInTheDocument();
        expect(screen.getByTestId('agent-detail-content-skeleton')).toBeInTheDocument();
        expect(screen.getByTestId('agent-test-chat-panel-skeleton')).toBeInTheDocument();
    });

    it('shows the project sidebar only when the user has it open', () => {
        const {rerender} = render(<ProjectAgentSkeleton key="closed" />);

        expect(screen.queryByTestId('projects-left-sidebar-skeleton')).not.toBeInTheDocument();

        useProjectsLeftSidebarStore.setState({projectLeftSidebarOpen: true});

        rerender(<ProjectAgentSkeleton key="open" />);

        expect(screen.getByTestId('projects-left-sidebar-skeleton')).toBeInTheDocument();
    });
});
