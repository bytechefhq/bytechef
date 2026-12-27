import {describe, it, expect, vi, beforeEach} from 'vitest';
import {render, screen, fireEvent, within} from '@testing-library/react';
import ConnectDialog from './ConnectDialog';
import {IntegrationType, PropertyType, WorkflowInputType} from './types';

describe('ConnectDialog', () => {
    const createConnectionProps = {
        closeDialog: vi.fn(),
        handleClick: vi.fn(),
        handleWorkflowToggle: vi.fn(),
        handleWorkflowInputChange: vi.fn(),
        integration: undefined,
        isOpen: true,
        selectedWorkflows: [],
        mergedWorkflows: [],
        workflowsView: false,
    };

    const editConnectionProps = {
        ...createConnectionProps,
        workflowsView: true,
        integration: {
            name: 'Test Integration',
            description: 'Integration description',
            workflows: [
                {
                    label: 'Test Workflow',
                    workflowUuid: 'workflow-123',
                    inputs: [],
                },
            ],
        },
        integrationInstance: {
            id: 123,
            enabled: true,
            credentialStatus: 'VALID',
            workflows: [
                {
                    workflowUuid: 'workflow-123',
                    enabled: true,
                    inputs: {
                        input1: 'test value',
                    },
                },
            ],
        },
        mergedWorkflows: [
            {
                label: 'Test Workflow',
                workflowUuid: 'workflow-123',
                enabled: true,
                inputs: [
                    {
                        name: 'input1',
                        label: 'Input 1',
                        type: 'STRING' as const,
                        value: 'test value',
                    },
                ],
            },
        ],
    };

    const createFormMock = (
        options: {
            errors?: Record<string, {message: string}>;
            isDirty?: boolean;
            isSubmitting?: boolean;
        } = {}
    ) => ({
        register: (name?: string) => ({
            name: name || 'test-field',
            defaultValue: undefined,
            ref: () => {},
            onInput: () => {},
            onChange: () => {},
            onBlur: () => {},
        }),
        handleSubmit: (callback?: (data: {[key: string]: unknown}) => void) => (e?: React.FormEvent) => {
            e?.preventDefault?.();
            callback?.({});
            return true;
        },
        formState: {
            errors: options.errors || {},
            isDirty: options.isDirty !== undefined ? options.isDirty : false,
            isSubmitting: options.isSubmitting !== undefined ? options.isSubmitting : false,
        },
    });

    describe('Rendering Tests', () => {
        beforeEach(() => {
            vi.clearAllMocks();
        });

        it('renders correctly with minimal props', () => {
            const {container} = render(<ConnectDialog {...createConnectionProps} />);

            expect(screen.getByTestId('dialog-overlay')).toBeInTheDocument();

            expect(container.querySelector('div[class*="dialogContainer"]')).toBeInTheDocument();
            expect(container.querySelector('header[class*="dialogHeader"]')).toBeInTheDocument();

            expect(screen.getByText('Unable to Load Integration')).toBeInTheDocument();

            expect(
                screen.getByText("We couldn't load the integration data. Please try again later.")
            ).toBeInTheDocument();
        });

        it('renders with proper accessibility attributes', () => {
            render(<ConnectDialog {...createConnectionProps} />);

            const closeButton = screen.getByRole('button', {name: /close dialog/i});

            expect(closeButton).toBeInTheDocument();
            expect(closeButton).toHaveAttribute('aria-label', 'Close Dialog');

            expect(closeButton.querySelector('img')).toBeInTheDocument();

            const cancelButton = screen.getByText('Close');

            expect(cancelButton).toBeInTheDocument();

            const overlay = screen.getByTestId('dialog-overlay');

            overlay.click();

            expect(createConnectionProps.closeDialog).toHaveBeenCalled();
        });

        it('displays error state when integration is null', () => {
            render(<ConnectDialog {...createConnectionProps} />);

            expect(screen.getByText('Unable to Load Integration')).toBeInTheDocument();

            expect(
                screen.getByText("We couldn't load the integration data. Please try again later.")
            ).toBeInTheDocument();

            expect(screen.getByText('Close')).toBeInTheDocument();

            expect(screen.queryByText('Continue')).not.toBeInTheDocument();

            expect(within(screen.getByRole('contentinfo')).getByText(/Powered by/)).toBeInTheDocument();
        });

        it('displays integration content when data is available', () => {
            const propsWithIntegration = {
                ...createConnectionProps,
                integration: {
                    name: 'Test Integration',
                    description: 'This is a test integration',
                    connectionConfig: {
                        authorizationType: '',
                        inputs: [],
                    },
                },
            };

            render(<ConnectDialog {...propsWithIntegration} />);

            expect(screen.getByText('This is a test integration')).toBeInTheDocument();

            const primaryButton = screen.getByRole('button', {name: /connect/i});

            expect(primaryButton).toBeInTheDocument();
            expect(primaryButton).toBeEnabled();

            const footer = screen.getByRole('contentinfo');

            expect(within(footer).getByText(/Powered by/)).toBeInTheDocument();
            expect(within(footer).getByRole('button', {name: /connect/i})).toBe(primaryButton);
        });

        it('shows a save error as an alert above the footer', () => {
            const integration = {connectionConfig: {authorizationType: '', inputs: []}, name: 'Test Integration'};

            const {rerender} = render(<ConnectDialog {...createConnectionProps} integration={integration} />);

            expect(screen.queryByRole('alert')).not.toBeInTheDocument();

            rerender(
                <ConnectDialog
                    {...createConnectionProps}
                    integration={integration}
                    saveError="Could not save the connection. Please try again."
                />
            );

            const alert = screen.getByRole('alert');

            expect(alert).toHaveTextContent('Could not save the connection. Please try again.');
            expect(
                alert.compareDocumentPosition(screen.getByRole('button', {name: /connect/i})) &
                    Node.DOCUMENT_POSITION_FOLLOWING
            ).toBeTruthy();
        });

        it('does not render when isOpen is false', () => {
            const closedProps = {
                ...createConnectionProps,
                isOpen: false,
            };

            const {container} = render(<ConnectDialog {...closedProps} />);

            expect(container.firstChild).toBeNull();

            expect(screen.queryByTestId('dialog-overlay')).not.toBeInTheDocument();
        });
    });

    describe('Component Composition Tests', () => {
        it('shows DialogContent when integration is available', () => {
            const props = {
                ...createConnectionProps,
                integration: {name: 'Test Integration', description: 'Description'},
            };
            render(<ConnectDialog {...props} />);

            expect(screen.getByText('Description')).toBeInTheDocument();
            expect(screen.queryByText('Unable to Load Integration')).not.toBeInTheDocument();
        });

        it('shows different content if we are editing instead of creating', () => {
            render(<ConnectDialog {...editConnectionProps} />);

            expect(screen.getByText('Disconnect')).toBeInTheDocument();

            expect(screen.getByTestId('workflows-container')).toBeInTheDocument();
            expect(screen.getByText('Enable, disable and manage your workflows below')).toBeInTheDocument();
        });
    });

    describe('User Interaction Tests', () => {
        it('calls closeDialog when escape key is pressed', () => {
            const closeMock = vi.fn();

            render(<ConnectDialog {...createConnectionProps} closeDialog={closeMock} />);

            fireEvent.keyDown(window, {key: 'Escape'});

            expect(closeMock).toHaveBeenCalled();
        });

        it('prevents event propagation when clicking inside dialog', () => {
            const closeMock = vi.fn();

            render(<ConnectDialog {...createConnectionProps} closeDialog={closeMock} />);

            fireEvent.click(screen.getByText('Unable to Load Integration'));

            expect(closeMock).not.toHaveBeenCalled();
        });
    });

    describe('Workflow Management UI Tests', () => {
        it('toggles workflow when switch is clicked', () => {
            const toggleMock = vi.fn();
            const propsWithToggle = {
                ...editConnectionProps,
                handleWorkflowToggle: toggleMock,
            };

            render(<ConnectDialog {...propsWithToggle} />);

            const workflowItem = screen.getByText('Test Workflow').closest('li');
            const toggleLabel = workflowItem?.querySelector('label[class*="toggleLabel"]');

            expect(toggleLabel).toBeInTheDocument();

            fireEvent.click(toggleLabel as Element);

            expect(toggleMock).toHaveBeenCalledWith('workflow-123', false);
        });

        it('shows input fields when workflow is selected', () => {
            const propsWithEnabledWorkflow = {
                ...editConnectionProps,
                selectedWorkflows: ['workflow-123'],
            };

            render(<ConnectDialog {...propsWithEnabledWorkflow} />);

            expect(screen.getByText('INPUTS')).toBeInTheDocument();
            expect(screen.getByLabelText('Input 1')).toBeInTheDocument();
        });

        it('shows and copies the webhook URL of an enabled workflow', async () => {
            const writeTextMock = vi.fn().mockResolvedValue(undefined);

            Object.assign(navigator, {clipboard: {writeText: writeTextMock}});

            const webhookUrl = 'https://bytechef.example.com/webhooks/abc';

            render(
                <ConnectDialog
                    {...editConnectionProps}
                    mergedWorkflows={[{...editConnectionProps.mergedWorkflows[0], staticWebhookUrl: webhookUrl}]}
                />
            );

            const workflowItem = screen.getByText('Test Workflow').closest('li') as HTMLElement;

            expect(within(workflowItem).getByText(webhookUrl)).toBeInTheDocument();

            fireEvent.click(within(workflowItem).getByRole('button', {name: 'Copy webhook URL'}));

            expect(writeTextMock).toHaveBeenCalledWith(webhookUrl);
            expect(await within(workflowItem).findByRole('button', {name: 'Copied'})).toBeInTheDocument();
        });

        it('explains the webhook URL in a tooltip', () => {
            render(
                <ConnectDialog
                    {...editConnectionProps}
                    mergedWorkflows={[
                        {
                            ...editConnectionProps.mergedWorkflows[0],
                            staticWebhookUrl: 'https://bytechef.example.com/webhooks/abc',
                        },
                    ]}
                />
            );

            expect(screen.getByRole('button', {name: 'About the webhook URL'})).toHaveAccessibleDescription(
                /start this workflow/
            );
        });

        it('hides the webhook URL of a disabled workflow', () => {
            const webhookUrl = 'https://bytechef.example.com/webhooks/abc';

            render(
                <ConnectDialog
                    {...editConnectionProps}
                    mergedWorkflows={[
                        {...editConnectionProps.mergedWorkflows[0], enabled: false, staticWebhookUrl: webhookUrl},
                    ]}
                />
            );

            expect(screen.queryByText('WEBHOOK URL')).not.toBeInTheDocument();
            expect(screen.queryByText(webhookUrl)).not.toBeInTheDocument();
        });
    });

    describe('Form Validation UI Tests', () => {
        it('displays validation errors when form has errors', () => {
            const props = {
                ...createConnectionProps,
                integration: {
                    name: 'Test Integration',
                    connectionConfig: {
                        authorizationType: '',
                        inputs: [{name: 'apiKey', label: 'API Key', required: true} as WorkflowInputType],
                    },
                } as IntegrationType,
                properties: [{name: 'apiKey', label: 'API Key', required: true}] as PropertyType[],
                form: createFormMock({
                    errors: {
                        apiKey: {message: 'API Key is required'},
                    },
                    isDirty: true,
                }),
            };

            const {container} = render(<ConnectDialog {...props} />);

            const errorElement = container.querySelector(`[class*="inputError"]`);

            expect(errorElement).toBeInTheDocument();
            expect(errorElement).toHaveTextContent('API Key is required');

            const fieldset = screen.getByLabelText('API Key', {exact: false}).closest('fieldset');

            expect(fieldset).toBeInTheDocument();

            const errorWithin = within(fieldset!).getByText('API Key is required');

            expect(errorWithin).toBeInTheDocument();
        });

        it('renders select dropdowns correctly when options are provided', () => {
            const props = {
                ...createConnectionProps,
                integration: {name: 'Test'} as IntegrationType,
                properties: [
                    {
                        name: 'country',
                        label: 'Country',
                        options: [
                            {label: 'USA', value: 'US'},
                            {label: 'Canada', value: 'CA'},
                            {label: 'UK', value: 'GB'},
                        ],
                    },
                ] as PropertyType[],
                form: createFormMock(),
            };

            render(<ConnectDialog {...props} />);

            const select = screen.getByRole('combobox', {name: /country/i});

            expect(select).toBeInTheDocument();

            expect(screen.getByText('Select Country')).toBeInTheDocument();
            expect(screen.getByText('USA')).toBeInTheDocument();
            expect(screen.getByText('Canada')).toBeInTheDocument();
            expect(screen.getByRole('option', {name: 'USA'})).toHaveValue('US');
        });

        it('preselects the default value of a property', () => {
            const props = {
                ...createConnectionProps,
                integration: {name: 'Test'} as IntegrationType,
                properties: [
                    {
                        defaultValue: 'HEADER',
                        label: 'Add to',
                        name: 'addTo',
                        options: [
                            {label: 'Header', value: 'HEADER'},
                            {label: 'QueryParams', value: 'QUERY_PARAMETERS'},
                        ],
                    },
                    {defaultValue: 'token', label: 'Key', name: 'key'},
                ] as PropertyType[],
                form: createFormMock(),
            };

            render(<ConnectDialog {...props} />);

            expect(screen.getByRole('combobox', {name: /add to/i})).toHaveValue('HEADER');
            expect(screen.getByRole('textbox', {name: /key/i})).toHaveValue('token');
        });

        it('renders a text input when options are empty', () => {
            const props = {
                ...createConnectionProps,
                integration: {name: 'Test'} as IntegrationType,
                properties: [{label: 'Value', name: 'value', options: []}] as unknown as PropertyType[],
                form: createFormMock(),
            };

            render(<ConnectDialog {...props} />);

            expect(screen.getByRole('textbox', {name: /value/i})).toBeInTheDocument();
        });

        it('displays required field indicators for required fields', () => {
            const props = {
                ...createConnectionProps,
                integration: {name: 'Test'} as IntegrationType,
                properties: [
                    {name: 'required', label: 'Required Field', required: true},
                    {name: 'optional', label: 'Optional Field', required: false},
                ] as PropertyType[],
                form: createFormMock(),
            };

            render(<ConnectDialog {...props} />);

            const requiredFieldset = screen.getByLabelText('Required Field', {exact: false}).closest('fieldset');
            const optionalFieldset = screen.getByLabelText('Optional Field', {exact: false}).closest('fieldset');

            expect(requiredFieldset).toBeInTheDocument();
            expect(optionalFieldset).toBeInTheDocument();

            expect(within(requiredFieldset!).getByText('*')).toBeInTheDocument();
            expect(within(optionalFieldset!).queryByText('*')).not.toBeInTheDocument();
        });
    });

    describe('Button Text and Icon Tests', () => {
        it('displays correct button text based on workflowsView and isOAuth2', () => {
            const oauth2Props = {
                ...createConnectionProps,
                integration: {name: 'Test'} as IntegrationType,
                workflowsView: false,
                isOAuth2: true,
            };

            const {rerender} = render(<ConnectDialog {...oauth2Props} />);

            expect(screen.getByText('Authorize')).toBeInTheDocument();
            expect(screen.getByTestId('authorize-icon')).toBeInTheDocument();

            rerender(
                <ConnectDialog
                    {...{
                        ...oauth2Props,
                        isOAuth2: false,
                        workflowsView: false,
                    }}
                />
            );

            expect(screen.getByText('Connect')).toBeInTheDocument();

            rerender(
                <ConnectDialog
                    {...{
                        ...oauth2Props,
                        isOAuth2: false,
                        workflowsView: true,
                    }}
                />
            );

            expect(screen.getByText('Disconnect')).toBeInTheDocument();
        });
    });

    describe('MCP Tools Tests', () => {
        it('displays the MCP tool label instead of its name', () => {
            render(
                <ConnectDialog
                    {...editConnectionProps}
                    mergedMcpTools={[{enabled: true, id: 1051, label: 'Send Email', name: 'sendEmail'}]}
                    mergedWorkflows={[]}
                />
            );

            const toolsContainer = screen.getByTestId('tools-container');

            expect(within(toolsContainer).getByText('Send Email')).toBeInTheDocument();
            expect(within(toolsContainer).queryByText('sendEmail')).not.toBeInTheDocument();
        });

        it('falls back to the MCP tool name when it has no label', () => {
            render(
                <ConnectDialog
                    {...editConnectionProps}
                    mergedMcpTools={[{enabled: true, id: 1051, name: 'sendEmail'}]}
                    mergedWorkflows={[]}
                />
            );

            const toolsContainer = screen.getByTestId('tools-container');

            expect(within(toolsContainer).getByText('sendEmail')).toBeInTheDocument();
        });

        it('shows the tools without tabs or workflows when toolsOnly is set', () => {
            render(
                <ConnectDialog
                    {...editConnectionProps}
                    mergedMcpTools={[{enabled: true, id: 1051, label: 'Send Email', name: 'sendEmail'}]}
                    toolsOnly
                />
            );

            expect(screen.queryByRole('tablist')).not.toBeInTheDocument();
            expect(screen.queryByText('Test Workflow')).not.toBeInTheDocument();
            expect(within(screen.getByTestId('tools-container')).getByText('Send Email')).toBeInTheDocument();
        });

        it('shows the tools container instead of the workflows when toolsOnly is set and there are no tools', () => {
            render(<ConnectDialog {...editConnectionProps} toolsOnly />);

            expect(screen.queryByText('Test Workflow')).not.toBeInTheDocument();
            expect(screen.getByTestId('tools-container')).toBeInTheDocument();
        });
    });

    describe('Field Mapping Tests', () => {
        it('renders the field mapping UI for a FIELD_MAPPING input', async () => {
            const executeAction = vi.fn();
            const getObjectTypes = vi.fn().mockResolvedValue([{label: 'Contacts', value: 'contacts'}]);

            render(
                <ConnectDialog
                    {...editConnectionProps}
                    executeAction={executeAction}
                    mapObjectFields={{
                        Contacts: {
                            applicationFields: {fields: [{label: 'Email', value: 'email'}]},
                            integrationFields: {get: vi.fn().mockResolvedValue([])},
                            objectTypes: {get: getObjectTypes},
                        },
                    }}
                    mergedWorkflows={[
                        {
                            enabled: true,
                            inputs: [
                                {
                                    label: 'Contact Mapping',
                                    name: 'contactMapping',
                                    objectName: 'Contacts',
                                    type: 'FIELD_MAPPING',
                                },
                            ],
                            label: 'Test Workflow',
                            workflowUuid: 'workflow-123',
                        },
                    ]}
                />
            );

            expect(await screen.findByRole('option', {name: 'Contacts'})).toBeInTheDocument();
            expect(screen.getByText('Email')).toBeInTheDocument();
            expect(getObjectTypes).toHaveBeenCalledWith(expect.objectContaining({executeAction}));
        });
    });

    describe('Form Submission Tests', () => {
        it('calls handleSubmit when form is submitted', () => {
            const handleClickMock = vi.fn();

            const props = {
                ...createConnectionProps,
                integration: {name: 'Test Integration'} as IntegrationType,
                properties: [{name: 'field1', label: 'Field 1', type: 'STRING'} as PropertyType],
                form: createFormMock(),
                handleClick: handleClickMock,
            };

            render(<ConnectDialog {...props} />);

            const submitButton = screen.getByRole('button', {name: /connect/i});

            fireEvent.click(submitButton);

            expect(handleClickMock).toHaveBeenCalled();
        });
    });

    describe('account name', () => {
        const integration = {description: 'Mail', name: 'Gmail', workflows: []} as unknown as IntegrationType;

        it('asks for a name only when connecting another account', () => {
            const onAccountNameChange = vi.fn();

            const {rerender} = render(<ConnectDialog {...createConnectionProps} integration={integration} />);

            expect(screen.queryByLabelText('Account name')).toBeNull();

            rerender(
                <ConnectDialog
                    {...createConnectionProps}
                    accountName=""
                    integration={integration}
                    onAccountNameChange={onAccountNameChange}
                />
            );

            fireEvent.change(screen.getByLabelText('Account name'), {target: {value: 'Work'}});

            expect(onAccountNameChange).toHaveBeenCalledWith('Work');
        });

        it('keeps the name out of the connection form, so that Enter does not submit it', () => {
            render(
                <ConnectDialog
                    {...createConnectionProps}
                    accountName=""
                    integration={integration}
                    onAccountNameChange={vi.fn()}
                />
            );

            expect(screen.getByLabelText('Account name').closest('form')).toBeNull();
        });
    });
});
