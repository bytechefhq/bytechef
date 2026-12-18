import {createRoot} from 'react-dom/client';

import '@/styles/index.css';

import ApiCollectionWidget from './ApiCollectionWidget';

import './apiCollectionViewer.css';

const fixtureMode =
    new URLSearchParams(window.location.search).has('fixture') || (import.meta.env.DEV && window.parent === window);

const rootElement = document.getElementById('root');

if (rootElement) {
    createRoot(rootElement).render(<ApiCollectionWidget fixtureMode={fixtureMode} />);
}
