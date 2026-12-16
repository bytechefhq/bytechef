import type {BudgetType} from './frameProtocol';

export type CountType = 'elements' | 'text' | 'textNodes';

export type TallyType = 'groups' | 'layers' | 'mergedCells';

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
    groups: 250,
    layers: 100,
    mergedCells: 20_000,
};

const MESSAGES_PER_SECOND = 60;
const TIME_PER_SECOND = 500;
const WINDOW_LENGTH = 1000;

export function createAllowance(amountPerSecond: number, maximum: number) {
    let available = maximum;
    let updatedAt = performance.now();

    return (amount = 1) => {
        const now = performance.now();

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
    const tallies: Record<TallyType, number> = {groups: 0, layers: 0, mergedCells: 0};

    const takeMessage = createAllowance(MESSAGES_PER_SECOND, MAXIMUMS.messages);
    const takeTime = createAllowance(TIME_PER_SECOND, MAXIMUMS.time);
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
        isExceeded: () => isExceeded,
        layout: (cost: number) => check('layout', cost <= MAXIMUMS.layout),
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
        time: (duration: number) => check('time', takeTime(duration)),
        work,
    };
}

export type BudgetsType = ReturnType<typeof createBudgets>;
