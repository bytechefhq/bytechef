import {render, screen, userEvent} from '@/shared/util/test-utils';
import {beforeEach, expect, it, vi} from 'vitest';

import AddMcpServerDialog from '../AddMcpServerDialog';

const hoisted = vi.hoisted(() => ({
    connectionDialogProps: undefined as Record<string, unknown> | undefined,
    slug: 'github' as string | null,
}));

vi.mock('@/shared/components/mcp-server/McpComponentDialogServerSelectionStep', () => ({
    default: ({onMcpServerSelect}: {onMcpServerSelect: (component: unknown, slug: string | null) => void}) => (
        <button onClick={() => onMcpServerSelect({name: 'mcpClient', version: 1}, hoisted.slug)}>Pick server</button>
    ),
}));

vi.mock('@/shared/queries/platform/componentDefinitions.queries', () => ({
    useGetComponentDefinitionQuery: ({componentName}: {componentName: string}, enabled: boolean) => ({
        data: enabled ? {name: componentName, title: 'MCP Client', version: 1} : undefined,
        isError: false,
    }),
}));

vi.mock('@/pages/automation/connections2/components/LazyConnectionDialog', () => ({
    default: (props: Record<string, unknown>) => {
        hoisted.connectionDialogProps = props;

        return <div>Connection form</div>;
    },
}));

beforeEach(() => {
    hoisted.connectionDialogProps = undefined;
    hoisted.slug = 'github';
});

it('opens a private connection form prefilled with the chosen server', async () => {
    const onClose = vi.fn();

    render(<AddMcpServerDialog onClose={onClose} />);

    await userEvent.click(screen.getByRole('button', {name: 'Pick server'}));

    expect(await screen.findByText('Connection form')).toBeInTheDocument();
    expect(hoisted.connectionDialogProps).toMatchObject({
        componentDefinition: {name: 'mcpClient'},
        initialPrefillValue: 'github',
        initialVisibility: 'PRIVATE',
        onClose,
    });
});

it('opens an empty private connection form for a custom server', async () => {
    hoisted.slug = null;

    render(<AddMcpServerDialog onClose={vi.fn()} />);

    await userEvent.click(screen.getByRole('button', {name: 'Pick server'}));

    expect(hoisted.connectionDialogProps).toMatchObject({initialVisibility: 'PRIVATE'});
    expect(hoisted.connectionDialogProps?.initialPrefillValue).toBeUndefined();
});
