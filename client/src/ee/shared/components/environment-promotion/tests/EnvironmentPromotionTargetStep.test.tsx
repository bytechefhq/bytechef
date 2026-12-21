import {PromotionResourceType} from '@/shared/middleware/graphql';
import {render, screen} from '@/shared/util/test-utils';
import userEvent from '@testing-library/user-event';
import {describe, expect, it, vi} from 'vitest';

import EnvironmentPromotionTargetStep from '../EnvironmentPromotionTargetStep';
import {EnvironmentPromotionPreviewType} from '../hooks/useEnvironmentPromotionDialog';

const makePreview = (overrides: Partial<EnvironmentPromotionPreviewType> = {}): EnvironmentPromotionPreviewType => ({
    changes: [],
    connections: [],
    destructiveChangesHash: 'hash-1',
    existingTargetId: null,
    existingTargetName: null,
    linkCandidates: [],
    resourceType: PromotionResourceType.ProjectDeployment,
    sourceEnvironmentId: '0',
    sourceId: 'source-1',
    targetEnvironmentId: '1',
    warnings: [],
    ...overrides,
});

const renderTargetStep = (preview: EnvironmentPromotionPreviewType, onLinkTarget = vi.fn()) =>
    render(
        <EnvironmentPromotionTargetStep
            isPreviewError={false}
            isPreviewLoading={false}
            onLinkTarget={onLinkTarget}
            onTargetEnvironmentIdChange={vi.fn()}
            preview={preview}
            previewError={null}
            targetEnvironmentId={1}
            targetEnvironmentLabel="STAGING"
            targetEnvironmentOptions={[{id: 1, label: 'STAGING'}]}
        />
    );

describe('EnvironmentPromotionTargetStep', () => {
    it('offers to update the unlinked deployment with the same name', async () => {
        const onLinkTarget = vi.fn().mockResolvedValue(undefined);

        renderTargetStep(makePreview({linkCandidates: [{name: 'chatgpt', targetId: '91'}]}), onLinkTarget);

        expect(screen.getByText('Will create')).toBeInTheDocument();
        expect(screen.getByText('"chatgpt" already exists in STAGING')).toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: 'Update it instead'}));

        expect(onLinkTarget).toHaveBeenCalledWith('91');
    });

    it('names each candidate when several deployments share the name', () => {
        renderTargetStep(
            makePreview({
                linkCandidates: [
                    {name: 'chatgpt', targetId: '91'},
                    {name: 'chatgpt', targetId: '92'},
                ],
            })
        );

        expect(screen.getByRole('button', {name: 'Update "chatgpt" (id 91) instead'})).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Update "chatgpt" (id 92) instead'})).toBeInTheDocument();
    });

    it('offers nothing when the source already has a linked target', () => {
        renderTargetStep(
            makePreview({
                existingTargetId: '91',
                existingTargetName: 'chatgpt',
                linkCandidates: [{name: 'chatgpt', targetId: '91'}],
            })
        );

        expect(screen.getByText('Will update chatgpt')).toBeInTheDocument();
        expect(screen.queryByRole('button', {name: 'Update it instead'})).not.toBeInTheDocument();
    });
});
