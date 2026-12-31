export interface ChatOpening {
    draft?: string;
}

const MAX_LINE_LENGTH = 200;

const listeners = new Set<(opening: ChatOpening) => void>();

export function openChat({draft}: ChatOpening = {}) {
    const opening = {draft: draft === undefined ? undefined : toShortLine(draft) || undefined};

    listeners.forEach((listener) => listener(opening));
}

export function toShortLine(text: string) {
    return text.replace(/\s+/g, ' ').trim().slice(0, MAX_LINE_LENGTH);
}

export function onOpenChat(listener: (opening: ChatOpening) => void) {
    listeners.add(listener);

    return () => {
        listeners.delete(listener);
    };
}
