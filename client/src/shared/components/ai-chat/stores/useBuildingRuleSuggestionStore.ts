import {create} from 'zustand';
import {devtools, persist} from 'zustand/middleware';

const MAX_OUTCOMES = 200;

export type BuildingRuleSuggestionOutcomeType = 'dismissed' | 'saved';

interface BuildingRuleSuggestionStateI {
    outcomes: Record<string, BuildingRuleSuggestionOutcomeType>;
    setOutcome: (suggestionId: string, outcome: BuildingRuleSuggestionOutcomeType) => void;
}

export const useBuildingRuleSuggestionStore = create<BuildingRuleSuggestionStateI>()(
    devtools(
        persist(
            (set) => ({
                outcomes: {},
                setOutcome: (suggestionId, outcome) =>
                    set((state) => ({
                        outcomes: Object.fromEntries(
                            [
                                ...Object.entries(state.outcomes).filter(([id]) => id !== suggestionId),
                                [suggestionId, outcome],
                            ].slice(-MAX_OUTCOMES)
                        ),
                    })),
            }),
            {
                name: 'bytechef.building-rule-suggestions',
            }
        ),
        {
            name: 'building-rule-suggestions',
        }
    )
);
