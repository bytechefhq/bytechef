type LoadType = () => Promise<void>;

interface LoadOptionsI {
    isAwaited: boolean;
}

interface TableI {
    loads: Map<LoadType, LoadOptionsI>;
    openWrites: number;
    refresh: RefreshI | null;
}

interface RefreshI {
    isDone: Promise<unknown>;
    start: () => void;
}

const MAXIMUM_REFRESH_DELAY = 1000;

const everyTableLoads = new Set<LoadType>();
const tables = new Map<string, TableI>();

export function registerEveryTableLoad(load: LoadType) {
    everyTableLoads.add(load);

    return () => {
        everyTableLoads.delete(load);
    };
}

export function registerTableLoad(key: string, load: LoadType, options: LoadOptionsI) {
    const {loads} = getTable(key);

    loads.set(load, options);

    return () => {
        loads.delete(load);
    };
}

export async function refreshAfterWrite(key: string, write: Promise<unknown>) {
    const table = getTable(key);

    const finishWrite = () => {
        table.openWrites--;

        if (table.openWrites === 0) {
            table.refresh?.start();
        }
    };

    table.openWrites++;

    try {
        await write;
    } catch (error) {
        finishWrite();

        throw error;
    }

    table.refresh ||= createRefresh(table);

    const {isDone} = table.refresh;

    finishWrite();

    await isDone;

    return write;
}

function createRefresh(table: TableI): RefreshI {
    let start: () => void = () => undefined;

    const isDone = new Promise<unknown>((resolve) => {
        start = () => {
            clearTimeout(timeoutId);

            table.refresh = null;

            const startedLoads = [...table.loads].map(([load, {isAwaited}]) => {
                const loading = load();

                return isAwaited ? loading : undefined;
            });

            everyTableLoads.forEach((load) => void load());

            resolve(Promise.all(startedLoads));
        };
    });

    const timeoutId = setTimeout(start, MAXIMUM_REFRESH_DELAY);

    return {isDone, start};
}

function getTable(key: string) {
    const table: TableI = tables.get(key) || {loads: new Map(), openWrites: 0, refresh: null};

    tables.set(key, table);

    return table;
}
