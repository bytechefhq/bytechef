export interface ChatOpening {
    draft?: string;
}

const MAX_DRAFT_LENGTH = 200;

const listeners = new Set<(opening: ChatOpening) => void>();

export function openChat({draft}: ChatOpening = {}) {
    const opening = {draft: draft?.replace(/\s+/g, ' ').trim().slice(0, MAX_DRAFT_LENGTH) || undefined};

    listeners.forEach((listener) => listener(opening));
}

export function onOpenChat(listener: (opening: ChatOpening) => void) {
    listeners.add(listener);

    return () => {
        listeners.delete(listener);
    };
}
