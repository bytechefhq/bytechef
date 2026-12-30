import * as React from 'react';

import {setHasAppIcon} from './AppIcon';
import * as appModule from './appModule';
import {settleRequest} from './calls';
import {receiveChatAnswered} from './chats';
import {reportError, setFirstAppLine} from './errors';
import {setUser} from './hooks';
import {isChatAnsweredMessage, isEventMessage, isResultMessage} from './protocol';
import {dispatchEvent, renderApp} from './reconciler';

import type {AppUserI} from './workerSource';

export type CompiledAppType = (
    require: (name: string) => unknown,
    exports: Record<string, unknown>,
    react: typeof React
) => void;

const COMPONENT_TYPES = ['react.forward_ref', 'react.lazy', 'react.memo'].map((name) => Symbol.for(name));

const MODULES: Record<string, unknown> = {
    '@bytechef/app': appModule,
    react: React,
};

export function receiveMessage(data: unknown) {
    if (isEventMessage(data)) {
        dispatchEvent(data);
    } else if (isResultMessage(data)) {
        settleRequest(data);
    } else if (isChatAnsweredMessage(data)) {
        receiveChatAnswered();
    }
}

export function startApp(user: AppUserI, compiledApp: CompiledAppType, firstAppLine: number, hasIcon: boolean) {
    setFirstAppLine(firstAppLine);
    setHasAppIcon(hasIcon);
    setUser(user);

    try {
        const exports: Record<string, unknown> = {};

        compiledApp(requireModule, exports, React);

        const {default: App} = exports;

        if (!isComponent(App)) {
            throw new Error('App.tsx must export a component as default.');
        }

        renderApp(React.createElement(App));
    } catch (error) {
        reportError(error, 'script');
    }
}

function isComponent(value: unknown): value is React.ComponentType {
    if (typeof value === 'function') {
        return true;
    }

    return (
        typeof value === 'object' &&
        value !== null &&
        '$$typeof' in value &&
        COMPONENT_TYPES.some((type) => type === value.$$typeof)
    );
}

function requireModule(name: string) {
    if (!Object.hasOwn(MODULES, name)) {
        throw new Error(`Cannot import '${name}'. Only 'react' and '@bytechef/app' are available.`);
    }

    return MODULES[name];
}
