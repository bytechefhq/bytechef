import {type ActionCommandI} from '@/shared/command-bar/types';
import {
    RECENT_COMMANDS_LIMIT,
    sanitizeRecentsByUserId,
    useCommandRecentsStore,
} from '@/shared/command-bar/useCommandRecentsStore';
import {beforeEach, describe, expect, it} from 'vitest';

const navigateCommand = (id: string): ActionCommandI => ({
    actions: [{to: `/${id}`, type: 'navigate'}],
    id,
    title: id.toUpperCase(),
});

describe('useCommandRecentsStore', () => {
    beforeEach(() => {
        useCommandRecentsStore.getState().reset();
    });

    it('records a navigate command, most recent first', () => {
        useCommandRecentsStore.getState().addRecent('1', navigateCommand('a'));
        useCommandRecentsStore.getState().addRecent('1', navigateCommand('b'));

        expect(useCommandRecentsStore.getState().recentsByUserId['1'].map((recent) => recent.id)).toEqual(['b', 'a']);
    });

    it('stores only the serialisable fields', () => {
        useCommandRecentsStore.getState().addRecent('1', navigateCommand('a'));

        expect(useCommandRecentsStore.getState().recentsByUserId['1'][0]).toEqual({
            actions: [{to: '/a', type: 'navigate'}],
            id: 'a',
            title: 'A',
        });
    });

    it('moves a repeated command back to the front without duplicating it', () => {
        useCommandRecentsStore.getState().addRecent('1', navigateCommand('a'));
        useCommandRecentsStore.getState().addRecent('1', navigateCommand('b'));
        useCommandRecentsStore.getState().addRecent('1', navigateCommand('a'));

        expect(useCommandRecentsStore.getState().recentsByUserId['1'].map((recent) => recent.id)).toEqual(['a', 'b']);
    });

    it('caps the list to the most recent entries and drops the oldest', () => {
        const totalAdded = RECENT_COMMANDS_LIMIT + 3;

        for (let index = 0; index < totalAdded; index++) {
            useCommandRecentsStore.getState().addRecent('1', navigateCommand(`command-${index}`));
        }

        const recents = useCommandRecentsStore.getState().recentsByUserId['1'];
        const expectedIds = Array.from(
            {length: RECENT_COMMANDS_LIMIT},
            (_, position) => `command-${totalAdded - 1 - position}`
        );

        expect(recents).toHaveLength(RECENT_COMMANDS_LIMIT);
        expect(recents.map((recent) => recent.id)).toEqual(expectedIds);
    });

    it('keeps users separate', () => {
        useCommandRecentsStore.getState().addRecent('1', navigateCommand('a'));
        useCommandRecentsStore.getState().addRecent('2', navigateCommand('b'));

        expect(useCommandRecentsStore.getState().recentsByUserId['1'].map((recent) => recent.id)).toEqual(['a']);
        expect(useCommandRecentsStore.getState().recentsByUserId['2'].map((recent) => recent.id)).toEqual(['b']);
    });

    it('records a command that navigates and then publishes an intent', () => {
        useCommandRecentsStore.getState().addRecent('1', {
            actions: [
                {to: '/automation/projects', type: 'navigate'},
                {key: 'project.create', type: 'intent'},
            ],
            id: 'create.project',
            title: 'Create project',
        });

        expect(useCommandRecentsStore.getState().recentsByUserId['1'][0].actions).toEqual([
            {to: '/automation/projects', type: 'navigate'},
            {key: 'project.create', type: 'intent'},
        ]);
    });

    it('does not record a command with a callback action', () => {
        useCommandRecentsStore
            .getState()
            .addRecent('1', {actions: [{run: () => {}, type: 'callback'}], id: 'a', title: 'A'});

        expect(useCommandRecentsStore.getState().recentsByUserId['1']).toBeUndefined();
    });

    it('does not record a command without actions', () => {
        useCommandRecentsStore.getState().addRecent('1', {actions: [], id: 'a', title: 'A'});

        expect(useCommandRecentsStore.getState().recentsByUserId['1']).toBeUndefined();
    });
});

describe('sanitizeRecentsByUserId', () => {
    it('keeps well-formed recents', () => {
        const recentsByUserId = {
            '1': [
                {actions: [{to: '/a', type: 'navigate'}], id: 'a', title: 'A'},
                {actions: [{key: 'project.create', type: 'intent'}], id: 'b', title: 'B'},
            ],
        };

        expect(sanitizeRecentsByUserId(recentsByUserId)).toEqual(recentsByUserId);
    });

    it('drops recents with a malformed shape or an unknown intent key', () => {
        const sanitized = sanitizeRecentsByUserId({
            '1': [
                {actions: [{to: '/a', type: 'navigate'}], id: 'a', title: 'A'},
                {actions: [{key: 'unknown.intent', type: 'intent'}], id: 'b', title: 'B'},
                {actions: [{run: 'code', type: 'callback'}], id: 'c', title: 'C'},
                {actions: [], id: 'd', title: 'D'},
                {id: 'e', title: 'E'},
                null,
                'f',
            ],
        });

        expect(sanitized['1'].map((recent) => recent.id)).toEqual(['a']);
    });

    it('drops users whose recents are not a list and ignores a non-object state', () => {
        expect(sanitizeRecentsByUserId({'1': 'broken'})).toEqual({});
        expect(sanitizeRecentsByUserId(undefined)).toEqual({});
        expect(sanitizeRecentsByUserId('broken')).toEqual({});
    });

    it('caps a stored list that is longer than the limit', () => {
        const stored = Array.from({length: RECENT_COMMANDS_LIMIT + 2}, (_, index) => ({
            actions: [{to: `/${index}`, type: 'navigate'}],
            id: `command-${index}`,
            title: `Command ${index}`,
        }));

        expect(sanitizeRecentsByUserId({'1': stored})['1']).toHaveLength(RECENT_COMMANDS_LIMIT);
    });
});
