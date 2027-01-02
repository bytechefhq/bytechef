import type {BudgetType} from './frameProtocol';

export type CountType = 'elements' | 'text' | 'textNodes';

export type TallyType =
    'chartMarks' | 'charts' | 'fileFields' | 'gridSpans' | 'groups' | 'layers' | 'mergedCells' | 'pictures';

export const MAXIMUMS: Record<BudgetType, number> = {
    callData: 10_000_000,
    calls: 200,
    elements: 5000,
    layout: 1_000_000,
    messages: 300,
    operations: 5000,
    text: 500_000,
    textNodes: 10_000,
    time: 4000,
    work: 1_000_000,
};

const TALLY_MAXIMUMS: Record<TallyType, number> = {
    chartMarks: 10_000,
    charts: 50,
    fileFields: 50,
    gridSpans: 20_000,
    groups: 250,
    layers: 100,
    mergedCells: 20_000,
    pictures: 500,
};

const MAXIMUM_OPTION_LENGTH = 10_000;
const MAXIMUM_RARE_CHARACTERS = 5000;
const MESSAGES_PER_SECOND = 60;
const RARE_CHARACTER_PATTERN = /[\u{10000}-\u{10ffff}]/gu;
const TIME_PER_SECOND = 500;
const WINDOW_LENGTH = 1000;

export function createAllowance(amountPerSecond: number, maximum: number, getTime = () => performance.now()) {
    let available = maximum;
    let updatedAt = getTime();

    return (amount = 1) => {
        const now = getTime();

        available = Math.min(maximum, available + ((now - updatedAt) * amountPerSecond) / 1000);
        updatedAt = now;

        if (amount > available) {
            return false;
        }

        available -= amount;

        return true;
    };
}

export function createRateLimit(maximum: number, windowLength = WINDOW_LENGTH) {
    const entries: {amount: number; time: number}[] = [];

    let total = 0;

    return (amount = 1) => {
        const now = performance.now();

        while (entries.length > 0 && now - entries[0].time > windowLength) {
            total -= entries.shift()!.amount;
        }

        if (total + amount > maximum) {
            return false;
        }

        const lastEntry = entries.at(-1);

        if (lastEntry?.time === now) {
            lastEntry.amount += amount;
        } else {
            entries.push({amount, time: now});
        }

        total += amount;

        return true;
    };
}

export function createBudgets(onExceeded: (budget: BudgetType) => void) {
    const counts: Record<CountType, number> = {elements: 0, text: 0, textNodes: 0};
    const tallies: Record<TallyType, number> = {
        chartMarks: 0,
        charts: 0,
        fileFields: 0,
        gridSpans: 0,
        groups: 0,
        layers: 0,
        mergedCells: 0,
        pictures: 0,
    };

    const rareCharacters = new Set<string>();

    let busyTime = 0;

    const getIdleTime = () => performance.now() - busyTime;

    const takeMessage = createAllowance(MESSAGES_PER_SECOND, MAXIMUMS.messages, getIdleTime);
    const takeTime = createAllowance(TIME_PER_SECOND, MAXIMUMS.time, getIdleTime);
    const takeWork = createRateLimit(MAXIMUMS.work);

    let isExceeded = false;

    const check = (budget: BudgetType, isWithinBudget: boolean) => {
        if (!isWithinBudget && !isExceeded) {
            isExceeded = true;

            onExceeded(budget);
        }

        return isWithinBudget;
    };

    const work = (amount: number) => check('work', takeWork(amount));

    return {
        getCount: (count: CountType) => counts[count],
        isExceeded: () => isExceeded,
        layout: (cost: number) => check('layout', cost <= MAXIMUMS.layout),
        option: (textLength: number) => check('text', textLength <= MAXIMUM_OPTION_LENGTH),
        rareCharacters: (text: string) => {
            for (const [character] of text.matchAll(RARE_CHARACTER_PATTERN)) {
                rareCharacters.add(character);
            }

            return check('text', rareCharacters.size <= MAXIMUM_RARE_CHARACTERS);
        },
        release: (tally: TallyType, amount: number) => {
            tallies[tally] -= amount;
        },
        reserve: (count: CountType, amount: number) => {
            if (!check(count, counts[count] + amount <= MAXIMUMS[count])) {
                return false;
            }

            counts[count] += amount;

            return true;
        },
        startMessage: () => check('messages', takeMessage()),
        take: (tally: TallyType, amount: number) => {
            if (tallies[tally] + amount > TALLY_MAXIMUMS[tally]) {
                return false;
            }

            tallies[tally] += amount;

            return true;
        },
        takeOperations: (operationCount: number) =>
            check('operations', operationCount <= MAXIMUMS.operations) && work(operationCount),
        time: (duration: number) => {
            busyTime += duration;

            return check('time', takeTime(duration));
        },
        work,
    };
}

export type BudgetsType = ReturnType<typeof createBudgets>;
