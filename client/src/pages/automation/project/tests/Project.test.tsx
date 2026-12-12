import Project from '@/pages/automation/project/Project';
import {render, screen} from '@testing-library/react';
import {describe, expect, it, vi} from 'vitest';

vi.mock('@/pages/automation/project/components/editor-getting-started/EditorGettingStartedOverlay', () => ({
    default: () => null,
}));

vi.mock('@/pages/automation/project/components/project-header/ProjectHeader', () => ({default: () => null}));

vi.mock('@/pages/automation/project/components/projects-sidebar/ProjectsLeftSidebar', () => ({default: () => null}));

vi.mock('@/pages/automation/project/hooks/useProject', () => ({
    useProject: () => ({projectId: 1, projectWorkflowId: 2}),
}));

vi.mock('@/pages/platform/workflow-editor/WorkflowEditorLayout', () => ({
    default: ({registerCommands}: {registerCommands?: boolean}) => (
        <div data-register-commands={registerCommands} data-testid="workflow-editor-layout" />
    ),
}));

vi.mock('@/pages/platform/workflow-editor/components/WorkflowExecutionsTestOutput', () => ({default: () => null}));

vi.mock('@/pages/platform/workflow-editor/hooks/useRegisterWorkflowEditorCommands', () => ({
    useRegisterWorkflowEditorCommands: vi.fn(),
}));

vi.mock('@/pages/platform/workflow-editor/hooks/useRun', () => ({useRun: () => ({runDisabled: false})}));

vi.mock('@/pages/platform/workflow-editor/hooks/useTestRunChatTrigger', () => ({default: () => false}));

vi.mock('@/shared/components/WorkflowTestRunLeaveDialog', () => ({default: () => null}));

vi.mock('@/shared/components/copilot/hooks/useCopilotLayoutShifted', () => ({default: () => false}));

vi.mock('@/shared/hooks/useWorkflowTestRunGuard', () => ({useWorkflowTestRunGuard: () => ({})}));

vi.mock('@/shared/queries/automation/projects.queries', () => ({useGetProjectQuery: () => ({data: undefined})}));

describe('Project', () => {
    it('lets the editor register its commands', () => {
        render(<Project />);

        expect(screen.getByTestId('workflow-editor-layout')).toHaveAttribute('data-register-commands', 'true');
    });
});
