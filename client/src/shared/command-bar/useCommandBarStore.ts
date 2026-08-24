import {type ParentCommandI} from '@/shared/command-bar/types';
import {create} from 'zustand';
import {devtools} from 'zustand/middleware';

interface CommandBarStateI {
    open: boolean;
    popCommand: () => void;
    pushCommand: (command: ParentCommandI) => void;
    query: string;
    setOpen: (open: boolean) => void;
    setQuery: (query: string) => void;
    stack: ParentCommandI[];
}

export const useCommandBarStore = create<CommandBarStateI>()(
    devtools((set) => ({
        open: false,
        popCommand: () =>
            set((state) => ({
                query: '',
                stack: state.stack.slice(0, -1),
            })),
        pushCommand: (command: ParentCommandI) =>
            set((state) => ({
                query: '',
                stack: [...state.stack, command],
            })),
        query: '',
        setOpen: (open: boolean) => set(() => (open ? {open: true} : {open: false, query: '', stack: []})),
        setQuery: (query: string) => set(() => ({query})),
        stack: [],
    }))
);
