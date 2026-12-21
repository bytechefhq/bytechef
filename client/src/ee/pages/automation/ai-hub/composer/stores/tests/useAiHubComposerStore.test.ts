import {beforeEach, describe, expect, it} from 'vitest';

import {aiHubComposerStore, getSkillOnlyTurnText} from '../useAiHubComposerStore';

describe('useAiHubComposerStore', () => {
    beforeEach(() => {
        aiHubComposerStore.setState({resourcePickerOpen: false, selectedSkills: [], skillQuery: null});
    });

    describe('setResourcePickerOpen', () => {
        it('toggles the picker open flag', () => {
            aiHubComposerStore.getState().setResourcePickerOpen(true);

            expect(aiHubComposerStore.getState().resourcePickerOpen).toBe(true);

            aiHubComposerStore.getState().setResourcePickerOpen(false);

            expect(aiHubComposerStore.getState().resourcePickerOpen).toBe(false);
        });
    });

    describe('setSkillQuery', () => {
        it('opens the skill menu with a query and closes it with null', () => {
            aiHubComposerStore.getState().setSkillQuery('ref');

            expect(aiHubComposerStore.getState().skillQuery).toBe('ref');

            aiHubComposerStore.getState().setSkillQuery(null);

            expect(aiHubComposerStore.getState().skillQuery).toBeNull();
        });
    });

    describe('selected skills', () => {
        it('does not add the same skill twice', () => {
            aiHubComposerStore.getState().addSelectedSkill({id: 's1', name: 'Refunds'});
            aiHubComposerStore.getState().addSelectedSkill({id: 's1', name: 'Refunds'});

            expect(aiHubComposerStore.getState().selectedSkills).toEqual([{id: 's1', name: 'Refunds'}]);
        });

        it('keeps the order skills were added in', () => {
            aiHubComposerStore.getState().addSelectedSkill({id: 's1', name: 'Refunds'});
            aiHubComposerStore.getState().addSelectedSkill({id: 's2', name: 'Triage'});

            expect(aiHubComposerStore.getState().selectedSkills.map((skill) => skill.id)).toEqual(['s1', 's2']);
        });

        it('removes a skill by id', () => {
            aiHubComposerStore.getState().setSelectedSkills([
                {id: 's1', name: 'Refunds'},
                {id: 's2', name: 'Triage'},
            ]);
            aiHubComposerStore.getState().removeSelectedSkill('s1');

            expect(aiHubComposerStore.getState().selectedSkills).toEqual([{id: 's2', name: 'Triage'}]);
        });
    });

    describe('getSkillOnlyTurnText', () => {
        it('uses the singular for one skill and the plural otherwise', () => {
            expect(getSkillOnlyTurnText(1)).toBe('Use the selected skill.');
            expect(getSkillOnlyTurnText(2)).toBe('Use the selected skills.');
        });
    });
});
