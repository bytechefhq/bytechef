import {create} from 'zustand';
import {devtools, persist} from 'zustand/middleware';

interface CopilotEmptyWorkflowHintStateI {
    available: boolean;
    dismissed: boolean;
    setAvailable: (available: boolean) => void;
    setDismissed: (dismissed: boolean) => void;
}

export const useCopilotEmptyWorkflowHintStore = create<CopilotEmptyWorkflowHintStateI>()(
    devtools(
        persist(
            (set) => ({
                available: false,
                dismissed: false,
                setAvailable: (available) => set(() => ({available})),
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
