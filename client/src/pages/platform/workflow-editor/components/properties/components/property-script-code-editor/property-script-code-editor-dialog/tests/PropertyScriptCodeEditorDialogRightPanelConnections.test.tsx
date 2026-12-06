import {render, resetAll, screen, userEvent, windowResizeObserver} from '@/shared/util/test-utils';
import {afterEach, beforeEach, describe, expect, it, vi} from 'vitest';

import PropertyScriptCodeEditorDialogRightPanelConnections from '../PropertyScriptCodeEditorDialogRightPanelConnections';

const hoisted = vi.hoisted(() => {
    return {
        mockHandleCloseConnectionNote: vi.fn(),
        mockHandleOnRemoveClick: vi.fn(),
        mockHandleOnSubmit: vi.fn(),
        mockSetShowNewConnectionDialog: vi.fn(),
        mockUseCreateConnectionMutation: vi.fn(),
        mockUseGetConnectionTagsQuery: vi.fn(),
        storeState: {
            componentDefinitions: [{name: 'slack', title: 'Slack', version: 1}],
            showConnectionNote: true,
            showNewConnectionDialog: false,
            workflowTestConfigurationConnections: [] as Array<{connectionId: number; workflowConnectionKey: string}>,
        },
    };
});

vi.mock('../hooks/usePropertyScriptCodeEditorDialogRightPanelConnections', () => ({
    usePropertyScriptCodeEditorDialogRightPanelConnections: () => ({
        ConnectionKeys: {
            connectionTags: ['connectionTags'],
            connections: ['connections'],
        },
        componentDefinitions: hoisted.storeState.componentDefinitions,
        handleCloseConnectionNote: hoisted.mockHandleCloseConnectionNote,
        handleOnRemoveClick: hoisted.mockHandleOnRemoveClick,
        handleOnSubmit: hoisted.mockHandleOnSubmit,
        setShowNewConnectionDialog: hoisted.mockSetShowNewConnectionDialog,
        showConnectionNote: hoisted.storeState.showConnectionNote,
        showNewConnectionDialog: hoisted.storeState.showNewConnectionDialog,
        useCreateConnectionMutation: hoisted.mockUseCreateConnectionMutation,
        useGetConnectionTagsQuery: hoisted.mockUseGetConnectionTagsQuery,
        workflowTestConfigurationConnections: hoisted.storeState.workflowTestConfigurationConnections,
    }),
}));

vi.mock('../PropertyScriptCodeEditorDialogRightPanelConnectionsDelivery', () => ({
    default: ({language}: {language: string}) => <div data-testid="connections-delivery">{language}</div>,
}));

vi.mock('../PropertyScriptCodeEditorDialogRightPanelConnectionsLabel', () => ({
    default: ({
        componentConnection,
        onRemoveClick,
    }: {
        componentConnection: {key: string};
        onRemoveClick: () => void;
    }) => (
        <div data-testid={`connection-label-${componentConnection.key}`}>
            <span>{componentConnection.key}</span>

            <button data-testid={`remove-btn-${componentConnection.key}`} onClick={onRemoveClick}>
                Remove
            </button>
        </div>
    ),
}));

vi.mock('../PropertyScriptCodeEditorDialogRightPanelConnectionsSelect', () => ({
    default: ({componentConnection}: {componentConnection: {key: string}}) => (
        <div data-testid={`connection-select-${componentConnection.key}`}>Select for {componentConnection.key}</div>
    ),
}));

vi.mock('../PropertyScriptCodeEditorDialogRightPanelConnectionsPopover', () => ({
    default: ({onSubmit, triggerNode}: {onSubmit: (values: unknown) => void; triggerNode?: React.ReactNode}) => (
        <div data-testid="connections-popover">
            {triggerNode || <button data-testid="add-component-btn">Add Connection</button>}

            <button
                data-testid="submit-popover-btn"
                onClick={() => onSubmit({componentName: 'slack', componentVersion: 1, name: 'mySlack'})}
            >
                Submit
            </button>
        </div>
    ),
}));

vi.mock('@/shared/components/connection/ConnectionDialog', () => ({
    default: ({onClose}: {onClose: () => void}) => (
        <div data-testid="connection-dialog">
            Connection Dialog
            <button data-testid="close-dialog-btn" onClick={onClose}>
                Close
            </button>
        </div>
    ),
}));

describe('PropertyScriptCodeEditorDialogRightPanelConnections', () => {
    const defaultProps = {
        componentConnections: [
            {componentName: 'slack', componentVersion: 1, key: 'slack_1', required: true, workflowNodeName: 'testNode'},
            {
                componentName: 'github',
                componentVersion: 1,
                key: 'github_1',
                required: false,
                workflowNodeName: 'testNode',
            },
        ],
        language: 'shell',
        workflow: {
            definition: '{}',
            id: 'workflow-1',
            tasks: [],
            version: 1,
        },
        workflowNodeName: 'testNode',
    };

    beforeEach(() => {
        windowResizeObserver();
        hoisted.storeState.showConnectionNote = true;
        hoisted.storeState.showNewConnectionDialog = false;
        hoisted.storeState.workflowTestConfigurationConnections = [];
    });

    afterEach(() => {
        resetAll();
        vi.clearAllMocks();
    });

    describe('rendering', () => {
        it('should render the Connections title', () => {
            render(<PropertyScriptCodeEditorDialogRightPanelConnections {...defaultProps} />);

            expect(screen.getByText('Connections')).toBeInTheDocument();
        });
    });

    describe('connection delivery', () => {
        it('should explain how the script receives connections for the dialog language', () => {
            render(<PropertyScriptCodeEditorDialogRightPanelConnections {...defaultProps} />);

            expect(screen.getByTestId('connections-delivery')).toHaveTextContent('shell');
        });

        it('should explain how the script receives connections when none are defined yet', () => {
            render(<PropertyScriptCodeEditorDialogRightPanelConnections {...defaultProps} componentConnections={[]} />);

            expect(screen.getByTestId('connections-delivery')).toHaveTextContent('shell');
        });
    });

    describe('when component connections exist', () => {
        it('should render connection labels for each connection', () => {
            render(<PropertyScriptCodeEditorDialogRightPanelConnections {...defaultProps} />);

            expect(screen.getByTestId('connection-label-slack_1')).toBeInTheDocument();
            expect(screen.getByTestId('connection-label-github_1')).toBeInTheDocument();
        });

        it('should render connection selects for each connection', () => {
            render(<PropertyScriptCodeEditorDialogRightPanelConnections {...defaultProps} />);

            expect(screen.getByTestId('connection-select-slack_1')).toBeInTheDocument();
            expect(screen.getByTestId('connection-select-github_1')).toBeInTheDocument();
        });

        it('should render add component popover', () => {
            render(<PropertyScriptCodeEditorDialogRightPanelConnections {...defaultProps} />);

            expect(screen.getByTestId('connections-popover')).toBeInTheDocument();
        });

        it('should call handleOnRemoveClick when remove button is clicked', async () => {
            const user = userEvent.setup();

            render(<PropertyScriptCodeEditorDialogRightPanelConnections {...defaultProps} />);

            await user.click(screen.getByTestId('remove-btn-slack_1'));

            expect(hoisted.mockHandleOnRemoveClick).toHaveBeenCalledWith('slack_1');
        });

        it('should call handleOnSubmit when popover form is submitted', async () => {
            const user = userEvent.setup();

            render(<PropertyScriptCodeEditorDialogRightPanelConnections {...defaultProps} />);

            await user.click(screen.getByTestId('submit-popover-btn'));

            expect(hoisted.mockHandleOnSubmit).toHaveBeenCalledWith({
                componentName: 'slack',
                componentVersion: 1,
                name: 'mySlack',
            });
        });
    });

    describe('when no component connections exist', () => {
        it('should display empty state message', () => {
            render(<PropertyScriptCodeEditorDialogRightPanelConnections {...defaultProps} componentConnections={[]} />);

            expect(screen.getByText('No defined connections')).toBeInTheDocument();
            expect(
                screen.getByText('You have not defined any connection to use inside this script yet.')
            ).toBeInTheDocument();
        });

        it('should display add component button', () => {
            render(<PropertyScriptCodeEditorDialogRightPanelConnections {...defaultProps} componentConnections={[]} />);

            expect(screen.getByTestId('connections-popover')).toBeInTheDocument();
        });

        it('should display connection note when showConnectionNote is true', () => {
            hoisted.storeState.showConnectionNote = true;

            render(<PropertyScriptCodeEditorDialogRightPanelConnections {...defaultProps} componentConnections={[]} />);

            expect(screen.getByText('Note')).toBeInTheDocument();
            expect(
                screen.getByText('The selected connections are used for testing purposes only.')
            ).toBeInTheDocument();
        });

        it('should not display connection note when showConnectionNote is false', () => {
            hoisted.storeState.showConnectionNote = false;

            render(<PropertyScriptCodeEditorDialogRightPanelConnections {...defaultProps} componentConnections={[]} />);

            expect(screen.queryByText('Note')).not.toBeInTheDocument();
        });

        it('should call handleCloseConnectionNote when note close button is clicked', async () => {
            const user = userEvent.setup();
            hoisted.storeState.showConnectionNote = true;

            render(<PropertyScriptCodeEditorDialogRightPanelConnections {...defaultProps} componentConnections={[]} />);

            const closeNoteButton = screen.getByTitle('Close the note');

            await user.click(closeNoteButton);

            expect(hoisted.mockHandleCloseConnectionNote).toHaveBeenCalled();
        });
    });

    describe('connection dialog', () => {
        it('should render connection dialog when showNewConnectionDialog is true', () => {
            hoisted.storeState.showNewConnectionDialog = true;

            render(<PropertyScriptCodeEditorDialogRightPanelConnections {...defaultProps} />);

            expect(screen.getByTestId('connection-dialog')).toBeInTheDocument();
        });

        it('should not render connection dialog when showNewConnectionDialog is false', () => {
            hoisted.storeState.showNewConnectionDialog = false;

            render(<PropertyScriptCodeEditorDialogRightPanelConnections {...defaultProps} />);

            expect(screen.queryByTestId('connection-dialog')).not.toBeInTheDocument();
        });

        it('should call setShowNewConnectionDialog(false) when dialog is closed', async () => {
            const user = userEvent.setup();
            hoisted.storeState.showNewConnectionDialog = true;

            render(<PropertyScriptCodeEditorDialogRightPanelConnections {...defaultProps} />);

            await user.click(screen.getByTestId('close-dialog-btn'));

            expect(hoisted.mockSetShowNewConnectionDialog).toHaveBeenCalledWith(false);
        });
    });
});
