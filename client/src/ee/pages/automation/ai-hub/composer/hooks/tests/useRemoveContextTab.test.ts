import {aiHubChatsStore} from '@/ee/pages/automation/ai-hub/chats/stores/useAiHubChatsStore';
import useRemoveContextTab from '@/ee/pages/automation/ai-hub/composer/hooks/useRemoveContextTab';
import {type AiHubTabType, aiHubTabsStore} from '@/ee/pages/automation/ai-hub/stores/useAiHubTabsStore';
import {useSourceDraftStore} from '@/shared/stores/useSourceDraftStore';
import {renderHook} from '@testing-library/react';
import {beforeEach, describe, expect, it, vi} from 'vitest';

const hoisted = vi.hoisted(() => ({
    artifactsRef: {current: [] as Array<{artifactId: string; type: string}>},
}));

vi.mock('@/ee/pages/automation/ai-hub/chats/hooks/useCurrentAiHubChat', () => ({default: () => undefined}));

vi.mock('@/shared/middleware/graphql', async (importOriginal) => ({
    ...(await importOriginal<object>()),
    useAiHubChatArtifactsByAiHubChatQuery: (_variables: unknown, {select}: {select: (data: unknown) => unknown}) => ({
        data: select({aiHubChatArtifactsByAiHubChat: hoisted.artifactsRef.current}),
    }),
}));

const FILE_TAB: AiHubTabType = {id: 'tab-file', kind: 'file', name: 'report.pdf', resourceId: '12'};

const removeFileTab = () => {
    const {result} = renderHook(() => useRemoveContextTab());

    result.current(FILE_TAB);
};

describe('useRemoveContextTab', () => {
    beforeEach(() => {
        hoisted.artifactsRef.current = [];

        aiHubChatsStore.getState().setCurrentChatId(5);
        aiHubTabsStore.setState({activeTabId: FILE_TAB.id, openTabs: [FILE_TAB]});
        useSourceDraftStore.getState().reset();
    });

    it.each(['FILE', 'BINARY_FILE'])('only drops a %s of the chat from the context', (type) => {
        hoisted.artifactsRef.current = [{artifactId: '12', type}];

        removeFileTab();

        expect(aiHubTabsStore.getState().openTabs).toEqual([
            {...FILE_TAB, excludedFromContext: true, removedFromContext: true},
        ]);
    });

    it('keeps the tab of a file with unsaved text', () => {
        useSourceDraftStore.getState().setDraft('assetFile:12', {content: 'unsaved'});

        removeFileTab();

        expect(aiHubTabsStore.getState().openTabs).toEqual([
            {...FILE_TAB, excludedFromContext: true, removedFromContext: true},
        ]);
    });

    it('closes the tab of a file the chat does not list', () => {
        hoisted.artifactsRef.current = [{artifactId: '13', type: 'FILE'}];

        removeFileTab();

        expect(aiHubTabsStore.getState().openTabs).toHaveLength(0);
    });
});
