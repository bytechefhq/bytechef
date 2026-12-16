import type {BudgetType} from './frameProtocol';

export type CountType = 'elements' | 'text' | 'textNodes';

export type TallyType = 'groups' | 'layers' | 'mergedCells';

export const MAXIMUMS: Record<BudgetType, number> = {
    calls: 200,
    elements: 5000,
    messages: 60,
    operations: 5000,
    text: 500_000,
    textNodes: 10_000,
    work: 1_000_000,
};

const TALLY_MAXIMUMS: Record<TallyType, number> = {
    groups: 250,
    layers: 100,
    mergedCells: 20_000,
};

const WINDOW_LENGTH = 1000;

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

    const takeMessage = createRateLimit(MAXIMUMS.messages);
    const takeWork = createRateLimit(MAXIMUMS.work);

    let isExceeded = false;

    const check = (budget: BudgetType, isWithinBudget: boolean) => {
        if (!isWithinBudget && !isExceeded) {
            isExceeded = true;

            onExceeded(budget);
        }

        return isWithinBudget;
    };

    return {
        isExceeded: () => isExceeded,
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
        takeOperations: (operationCount: number) => check('operations', operationCount <= MAXIMUMS.operations),
        work: (amount: number) => check('work', takeWork(amount)),
    };
}

export type BudgetsType = ReturnType<typeof createBudgets>;
