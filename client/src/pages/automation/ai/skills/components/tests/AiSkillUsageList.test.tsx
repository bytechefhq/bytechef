import {AiSkillUsage, AiSkillUsages} from '@/shared/middleware/graphql';
import {render, screen, within} from '@/shared/util/test-utils';
import {describe, expect, it} from 'vitest';

import AiSkillUsageList from '../AiSkillUsageList';

const usage = (values: Partial<AiSkillUsage>): AiSkillUsage => ({
    aiSkillVersion: 2,
    behind: false,
    ownerName: 'Support bot',
    ownerType: 'PROJECT',
    ownerVersion: 7,
    pinned: false,
    workflowId: 'workflow-1',
    workflowLabel: 'Handle refund',
    ...values,
});

const noUsages: AiSkillUsages = {drafts: [], hiddenDraftCount: 0, hiddenPublishedCount: 0, published: []};

describe('AiSkillUsageList', () => {
    it('lists published workflows and drafts with their version', () => {
        render(
            <AiSkillUsageList
                usages={{
                    ...noUsages,
                    drafts: [usage({aiSkillVersion: 1, ownerVersion: 8, pinned: true, workflowId: 'workflow-2'})],
                    published: [usage({behind: true})],
                }}
            />
        );

        const publishedList = within(screen.getByRole('list', {name: 'Published workflows'}));
        const draftList = within(screen.getByRole('list', {name: 'Drafts'}));

        expect(publishedList.getByText('Support bot, version 7, "Handle refund"')).toBeInTheDocument();
        expect(publishedList.getByText('V2')).toBeInTheDocument();
        expect(publishedList.getByText('Behind the latest')).toBeInTheDocument();
        expect(publishedList.queryByText('Pinned')).not.toBeInTheDocument();
        expect(draftList.getByText('Support bot, version 8, "Handle refund"')).toBeInTheDocument();
        expect(draftList.getByText('Pinned')).toBeInTheDocument();
    });

    it('counts the workflows the user cannot see', () => {
        render(
            <AiSkillUsageList
                usages={{...noUsages, hiddenDraftCount: 1, hiddenPublishedCount: 2, published: [usage({})]}}
            />
        );

        expect(screen.getByText('and 2 more you cannot see')).toBeInTheDocument();
        expect(screen.getByText('1 you cannot see')).toBeInTheDocument();
    });
});
