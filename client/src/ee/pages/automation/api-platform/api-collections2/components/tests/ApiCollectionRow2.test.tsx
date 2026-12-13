import {TooltipProvider} from '@/components/Tooltip/Tooltip';
import {ApiCollection} from '@/ee/shared/middleware/automation/api-platform';
import {render, screen, userEvent} from '@/shared/util/test-utils';
import {ReactNode} from 'react';
import {describe, expect, it, vi} from 'vitest';

import ApiCollectionRow2 from '../ApiCollectionRow2';

vi.mock('@/ee/pages/automation/api-platform/api-collections/components/hooks/useApiCollectionListItemActions', () => ({
    default: () => ({
        apiCollectionTagIds: [],
        dialogs: null,
        handleEnabledChange: vi.fn(),
        isEnablePending: false,
        menu: null,
        updateApiCollectionTagsMutation: {mutate: vi.fn()},
    }),
}));

vi.mock('@/shared/components/TagList', () => ({default: () => null}));

vi.mock('@/pages/automation/servers2/components/ServerRow', () => ({
    default: ({
        name,
        nameAddon,
        onOpen,
        selected,
        toolCountLabel,
    }: {
        name: string;
        nameAddon: ReactNode;
        onOpen: () => void;
        selected: boolean;
        toolCountLabel: string;
    }) => (
        <div>
            <button aria-pressed={selected} onClick={onOpen}>
                {name}
            </button>

            {nameAddon}

            <span>{toolCountLabel}</span>
        </div>
    ),
}));

vi.mock('@/ee/pages/automation/api-platform/api-collections/components/ApiCollectionSheet', () => ({
    default: ({apiCollection, onOpenChange}: {apiCollection: ApiCollection; onOpenChange: (open: boolean) => void}) => (
        <div aria-label={`${apiCollection.name} details`} role="dialog">
            <button onClick={() => onOpenChange(false)}>Close</button>
        </div>
    ),
}));

const apiCollection = (endpointCount: number) =>
    ({
        endpoints: Array.from({length: endpointCount}, (_, index) => ({id: index})),
        id: 4,
        name: 'Public API',
        projectVersion: 2,
    }) as unknown as ApiCollection;

const renderRow = (props: {arrived?: boolean; endpointCount?: number}) =>
    render(
        <TooltipProvider>
            <ApiCollectionRow2
                apiCollection={apiCollection(props.endpointCount ?? 2)}
                arrived={props.arrived}
                needsAttention={false}
            />
        </TooltipProvider>
    );

describe('ApiCollectionRow2', () => {
    it('opens the details sheet of an API collection that arrived from the Command Bar', () => {
        renderRow({arrived: true});

        expect(screen.getByRole('dialog', {name: 'Public API details'})).toBeInTheDocument();
        expect(screen.getByRole('button', {name: 'Public API'})).toHaveAttribute('aria-pressed', 'true');
    });

    it('opens and closes the details sheet when the user opens the row', async () => {
        renderRow({});

        expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
        expect(screen.getByText('2 endpoints')).toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: 'Public API'}));

        expect(screen.getByRole('dialog', {name: 'Public API details'})).toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: 'Close'}));

        expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    });

    it('counts a single endpoint in the singular', () => {
        renderRow({endpointCount: 1});

        expect(screen.getByText('1 endpoint')).toBeInTheDocument();
    });
});
