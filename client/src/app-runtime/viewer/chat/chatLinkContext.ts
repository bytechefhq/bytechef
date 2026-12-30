import {createContext} from 'react';

export interface ChatLinksI {
    onOpenLink: (address: URL) => void;
    publicUrl?: string;
}

export const ChatLinkContext = createContext<ChatLinksI>({onOpenLink: () => undefined});
