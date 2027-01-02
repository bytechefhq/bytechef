import {PromotionChangeKind, PromotionResourceType} from '@/shared/middleware/graphql';
import {render, screen, within} from '@/shared/util/test-utils';
import userEvent from '@testing-library/user-event';
import {describe, expect, it, vi} from 'vitest';

import EnvironmentPromotionConfirmStep from '../EnvironmentPromotionConfirmStep';
import {EnvironmentPromotionPreviewType} from '../hooks/useEnvironmentPromotionDialog';

const makePreview = (overrides: Partial<EnvironmentPromotionPreviewType> = {}): EnvironmentPromotionPreviewType => ({
    changes: [
        {
            assetType: 'MCP_TOOL',
            destructive: false,
            detail: null,
            key: 'tool-new',
            kind: PromotionChangeKind.Create,
            name: 'New tool',
            parentName: null,
        },
        {
            assetType: 'MCP_TOOL',
            destructive: false,
            detail: null,
            key: 'tool-changed',
            kind: PromotionChangeKind.Update,
            name: 'Changed tool',
            parentName: null,
        },
    ],
    connections: [],
    destructiveChangesHash: 'hash-1',
    existingTargetId: 'existing-1',
    existingTargetName: 'Existing Server',
    linkCandidates: [],
    resourceType: PromotionResourceType.McpServer,
    sourceEnvironmentId: '0',
    sourceId: 'source-1',
    targetEnvironmentId: '1',
    warnings: [],
    ...overrides,
});

describe('EnvironmentPromotionConfirmStep', () => {
    it('shows the counts and the acknowledgement only when destructive changes exist', async () => {
        const onDestructiveAcknowledgedChange = vi.fn();

        const {unmount} = render(
            <EnvironmentPromotionConfirmStep
                destructiveChangeCount={0}
                isDestructiveAcknowledged={false}
                onDestructiveAcknowledgedChange={onDestructiveAcknowledgedChange}
                preview={makePreview()}
                targetLabel="STAGING"
            />
        );

        expect(screen.getByText('1 to create')).toBeInTheDocument();
        expect(screen.getByText('1 to update')).toBeInTheDocument();
        expect(screen.getByText('0 to delete')).toBeInTheDocument();
        expect(screen.queryByRole('checkbox')).not.toBeInTheDocument();

        unmount();

        render(
            <EnvironmentPromotionConfirmStep
                destructiveChangeCount={1}
                isDestructiveAcknowledged={false}
                onDestructiveAcknowledgedChange={onDestructiveAcknowledgedChange}
                preview={makePreview({
                    changes: [
                        {
                            assetType: 'MCP_TOOL',
                            destructive: true,
                            detail: null,
                            key: 'tool-extra',
                            kind: PromotionChangeKind.Delete,
                            name: 'Extra tool',
                            parentName: null,
                        },
                    ],
                })}
                targetLabel="STAGING"
            />
        );

        expect(screen.getByText('1 to delete')).toBeInTheDocument();

        const checkbox = screen.getByRole('checkbox', {
            name: 'I understand 1 change(s) delete or overwrite data in STAGING',
        });

        expect(checkbox).not.toBeChecked();

        await userEvent.setup().click(checkbox);

        expect(onDestructiveAcknowledgedChange).toHaveBeenCalledWith(true);
    });

    it('lists the apps of the version with what each fills, newly uses or still needs, and the app warnings', () => {
        render(
            <EnvironmentPromotionConfirmStep
                destructiveChangeCount={0}
                isDestructiveAcknowledged={false}
                onDestructiveAcknowledgedChange={vi.fn()}
                preview={makePreview({
                    changes: [
                        {
                            assetType: 'App',
                            destructive: false,
                            detail: 'Filled in Production: table stock. May newly use in Production once confirmed there: workflow notify',
                            key: 'app-1',
                            kind: PromotionChangeKind.Update,
                            name: 'Customer portal',
                            parentName: 'Billing',
                        },
                        {
                            assetType: 'App',
                            destructive: false,
                            detail: 'Starts switched off in Production',
                            key: 'app-2',
                            kind: PromotionChangeKind.Create,
                            name: 'Invoice approvals',
                            parentName: 'Billing',
                        },
                        {
                            assetType: 'App',
                            destructive: false,
                            detail: 'No longer in this version',
                            key: 'app-3',
                            kind: PromotionChangeKind.Update,
                            name: 'Old screen',
                            parentName: 'Billing',
                        },
                        {
                            assetType: 'WORKFLOW',
                            destructive: false,
                            detail: null,
                            key: 'workflow-1',
                            kind: PromotionChangeKind.Update,
                            name: 'Approve invoice',
                            parentName: 'Billing',
                        },
                    ],
                    warnings: [
                        'App "Customer portal" needs what is not confirmed in Production: workflow notify (suggested deployment "Shared Production"). Someone with APP_MANAGE confirms it there.',
                        'Workflow "Approve invoice" uses a connection that is missing in Production.',
                    ],
                })}
                targetLabel="Production"
            />
        );

        const apps = screen.getByRole('region', {name: 'Apps'});

        const customerPortal = within(apps).getByRole('listitem', {name: 'Customer portal'});

        expect(within(customerPortal).getByText('Filled in Production: table stock')).toBeInTheDocument();
        expect(
            within(customerPortal).getByText('May newly use in Production once confirmed there: workflow notify')
        ).toBeInTheDocument();
        expect(
            within(within(apps).getByRole('listitem', {name: 'Invoice approvals'})).getByText(
                'Starts switched off in Production'
            )
        ).toBeInTheDocument();
        expect(
            within(within(apps).getByRole('listitem', {name: 'Old screen'})).getByText('No longer in this version')
        ).toBeInTheDocument();
        expect(within(apps).queryByText('Approve invoice')).not.toBeInTheDocument();
        expect(
            within(apps).getByText(/^App "Customer portal" needs what is not confirmed in Production/)
        ).toBeInTheDocument();
        expect(within(apps).queryByText(/uses a connection that is missing/)).not.toBeInTheDocument();
    });

    it('shows no Apps section when the version has no apps', () => {
        render(
            <EnvironmentPromotionConfirmStep
                destructiveChangeCount={0}
                isDestructiveAcknowledged={false}
                onDestructiveAcknowledgedChange={vi.fn()}
                preview={makePreview()}
                targetLabel="Production"
            />
        );

        expect(screen.queryByRole('region', {name: 'Apps'})).not.toBeInTheDocument();
    });
});
