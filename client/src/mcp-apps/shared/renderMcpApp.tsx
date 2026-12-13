import {type ReactNode} from 'react';
import {createRoot} from 'react-dom/client';

export function renderMcpApp(element: ReactNode) {
    const rootElement = document.getElementById('root');

    if (rootElement) {
        createRoot(rootElement).render(element);
    }
}
