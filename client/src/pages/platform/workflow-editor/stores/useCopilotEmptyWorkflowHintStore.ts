import {create} from 'zustand';
import {devtools, persist} from 'zustand/middleware';

interface CopilotEmptyWorkflowHintStateI {
    available: boolean;
    covered: boolean;
    dismissed: boolean;
    setAvailable: (available: boolean) => void;
    setCovered: (covered: boolean) => void;
    setDismissed: (dismissed: boolean) => void;
}

export const useCopilotEmptyWorkflowHintStore = create<CopilotEmptyWorkflowHintStateI>()(
    devtools(
        persist(
            (set) => ({
                available: false,
                covered: false,
                dismissed: false,
                setAvailable: (available) => set(() => ({available})),
                setCovered: (covered) => set(() => ({covered})),
                setDismissed: (dismissed) => set(() => ({dismissed})),
            }),
            {
                name: 'bytechef.copilot-empty-workflow-hint',
                partialize: (state) => ({dismissed: state.dismissed}),
            }
        ),
        {
            name: 'copilot-empty-workflow-hint',
        }
    )
);
