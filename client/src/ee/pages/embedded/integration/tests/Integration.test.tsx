import Integration from '@/ee/pages/embedded/integration/Integration';
import {render, screen} from '@testing-library/react';
import {describe, expect, it, vi} from 'vitest';

vi.mock('@/ee/pages/embedded/integration/components/integration-header/IntegrationHeader', () => ({
    default: () => null,
}));

vi.mock('@/ee/pages/embedded/integration/components/integrations-sidebar/IntegrationsLeftSidebar', () => ({
    default: () => null,
}));

vi.mock('@/ee/pages/embedded/integration/hooks/useIntegration', () => ({
    useIntegration: () => ({integrationId: 1, integrationWorkflowId: 2}),
}));

vi.mock('@/ee/shared/queries/embedded/integrations.queries', () => ({
    useGetIntegrationQuery: () => ({data: undefined}),
}));

vi.mock('@/pages/platform/workflow-editor/WorkflowEditorLayout', () => ({
    default: ({registerCommands}: {registerCommands?: boolean}) => (
        <div data-register-commands={registerCommands} data-testid="workflow-editor-layout" />
    ),
}));

vi.mock('@/pages/platform/workflow-editor/components/WorkflowExecutionsTestOutput', () => ({default: () => null}));

vi.mock('@/pages/platform/workflow-editor/hooks/useRun', () => ({useRun: () => ({runDisabled: false})}));

vi.mock('@/pages/platform/workflow-editor/hooks/useTestRunChatTrigger', () => ({default: () => false}));

vi.mock('@/shared/components/WorkflowTestRunLeaveDialog', () => ({default: () => null}));

vi.mock('@/shared/components/copilot/hooks/useCopilotLayoutShifted', () => ({default: () => false}));

vi.mock('@/shared/hooks/useWorkflowTestRunGuard', () => ({useWorkflowTestRunGuard: () => ({})}));

describe('Integration', () => {
    it('lets the editor register its commands', () => {
        render(<Integration />);

        expect(screen.getByTestId('workflow-editor-layout')).toHaveAttribute('data-register-commands', 'true');
    });
});
