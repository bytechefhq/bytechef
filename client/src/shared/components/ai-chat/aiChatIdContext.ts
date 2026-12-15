import {createContext, useContext} from 'react';

export const AiChatIdContext = createContext<string | undefined>(undefined);

export const useAiChatId = () => useContext(AiChatIdContext);
