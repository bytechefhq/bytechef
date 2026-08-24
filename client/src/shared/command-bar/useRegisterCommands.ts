import {type CommandType} from '@/shared/command-bar/types';
import {registerCommandSource} from '@/shared/command-bar/useCommandSourceRegistry';
import {useEffect, useRef} from 'react';

let nextHookSourceId = 0;

export function useRegisterCommands(commands: CommandType[]): void {
    const sourceIdRef = useRef<string | undefined>(undefined);

    if (!sourceIdRef.current) {
        sourceIdRef.current = `hook-${nextHookSourceId++}`;
    }

    useEffect(() => registerCommandSource({getCommands: () => commands, id: sourceIdRef.current!}), [commands]);
}
