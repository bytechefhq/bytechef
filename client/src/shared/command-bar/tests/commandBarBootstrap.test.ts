import {bootstrapCommandBar} from '@/shared/command-bar/commandBarBootstrap';
import {createCommandSource} from '@/shared/command-bar/sources/createCommandSource';
import {embeddedResourceCommandSource} from '@/shared/command-bar/sources/embeddedResourceCommandSource';
import {resourceCommandSource} from '@/shared/command-bar/sources/resourceCommandSource';
import {useCommandSourceRegistry} from '@/shared/command-bar/useCommandSourceRegistry';
import {beforeEach, describe, expect, it} from 'vitest';

describe('bootstrapCommandBar', () => {
    beforeEach(() => {
        useCommandSourceRegistry.getState().reset();
    });

    it('registers the resource, Embedded resource and create sources', () => {
        bootstrapCommandBar();

        expect(useCommandSourceRegistry.getState().sources).toEqual([
            resourceCommandSource,
            embeddedResourceCommandSource,
            createCommandSource,
        ]);
    });

    it('registers each source once when called again', () => {
        bootstrapCommandBar();
        bootstrapCommandBar();

        expect(useCommandSourceRegistry.getState().sources).toHaveLength(3);
    });

    it('registers the sources again after the registry was reset', () => {
        bootstrapCommandBar();

        useCommandSourceRegistry.getState().reset();

        bootstrapCommandBar();

        expect(useCommandSourceRegistry.getState().sources).toEqual([
            resourceCommandSource,
            embeddedResourceCommandSource,
            createCommandSource,
        ]);
    });
});
