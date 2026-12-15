import {create} from 'zustand';

export interface CreatedConnectionI {
    id: number;
    name: string;
}

interface PendingConnectionI extends CreatedConnectionI {
    chatKey: string;
}

interface AiChatPendingConnectionsStateI {
    addPendingConnection: (cardKey: string, pendingConnection: PendingConnectionI) => void;
    pendingConnections: Record<string, PendingConnectionI>;
    takePendingConnections: (chatKey: string) => CreatedConnectionI[];
}

export const aiChatPendingConnectionsStore = create<AiChatPendingConnectionsStateI>((set, get) => ({
    addPendingConnection: (cardKey, pendingConnection) =>
        set((state) => ({pendingConnections: {...state.pendingConnections, [cardKey]: pendingConnection}})),
    pendingConnections: {},
    takePendingConnections: (chatKey) => {
        const entries = Object.entries(get().pendingConnections);
        const chatConnections = entries
            .filter(([, pendingConnection]) => pendingConnection.chatKey === chatKey)
            .map(([, pendingConnection]) => pendingConnection);

        if (chatConnections.length > 0) {
            set({
                pendingConnections: Object.fromEntries(
                    entries.filter(([, pendingConnection]) => pendingConnection.chatKey !== chatKey)
                ),
            });
        }

        return chatConnections;
    },
}));
