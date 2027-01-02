import * as React from 'react';

import {setHasAppIcon} from './AppIcon';
import * as appModule from './appModule';
import {settleRequest} from './calls';
import {receiveChatAnswered} from './chats';
import {reportError, setFirstAppLine} from './errors';
import {setUser} from './hooks';
import {locate} from './locate';
import {isChatAnsweredMessage, isEventMessage, isLocateMessage, isResultMessage} from './protocol';
import {dispatchEvent, renderApp} from './reconciler';
import {createReactWithLines} from './sourceLines';

import type {AppUserI} from './workerSource';

export type CompiledAppType = (
    require: (name: string) => unknown,
    exports: Record<string, unknown>,
    react: typeof React
) => void;

const COMPONENT_TYPES = ['react.forward_ref', 'react.lazy', 'react.memo'].map((name) => Symbol.for(name));

export function receiveMessage(data: unknown) {
    if (isEventMessage(data)) {
        dispatchEvent(data);
    } else if (isResultMessage(data)) {
        settleRequest(data);
    } else if (isChatAnsweredMessage(data)) {
        receiveChatAnswered();
    } else if (isLocateMessage(data)) {
        locate(data);
    }
}

export function startApp(
    user: AppUserI,
    compiledApp: CompiledAppType,
    firstAppLine: number,
    hasIcon: boolean,
    withLines = false
) {
    setFirstAppLine(firstAppLine);
    setHasAppIcon(hasIcon);
    setUser(user);

    try {
        const exports: Record<string, unknown> = {};

        const appReact = withLines ? createReactWithLines() : React;

        const modules = {'@bytechef/app': appModule, react: appReact};

        compiledApp((name) => requireModule(modules, name), exports, appReact);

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

function requireModule(modules: Record<string, unknown>, name: string) {
    if (!Object.hasOwn(modules, name)) {
        throw new Error(`Cannot import '${name}'. Only 'react' and '@bytechef/app' are available.`);
    }

    return modules[name];
}
