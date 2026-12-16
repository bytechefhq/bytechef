import {reportError} from './errors';
import {receiveMessage, startApp} from './runtime';

self.addEventListener('error', (event) => {
    event.preventDefault();

    reportError(event.error ?? event.message, 'script');
});

self.addEventListener('message', ({data}) => receiveMessage(data));

self.addEventListener('unhandledrejection', (event) => {
    event.preventDefault();

    reportError(event.reason, 'promise');
});

Object.assign(self, {__start: startApp});
