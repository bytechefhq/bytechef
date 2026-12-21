import {render, screen, userEvent, within} from '@/shared/util/test-utils';
import {beforeAll, describe, expect, it, vi} from 'vitest';

import McpToolPermissionsPanel, {McpToolPermissionsPanelProps} from '../McpToolPermissionsPanel';

const tools = [
    {description: 'Finds pages', name: 'search', readOnly: true, title: 'Search'},
    {description: 'Reads one page', name: 'fetch', readOnly: true, title: null},
    {description: 'Writes a page', name: 'create-page', readOnly: false, title: 'Create page'},
];

const permissions = {
    knownReadOnlyTools: ['search', 'fetch'],
    readOnlyToolsPermission: 'allow',
    toolFilterType: 'permissions',
    writeToolsPermission: 'ask',
};

const renderPanel = (props: Partial<McpToolPermissionsPanelProps> = {}) => {
    const onChange = vi.fn();

    render(
        <McpToolPermissionsPanel askAvailable onChange={onChange} parameters={permissions} tools={tools} {...props} />
    );

    return {onChange, user: userEvent.setup()};
};

const readOnlySelect = () => screen.getByRole('combobox', {name: 'Read-only tools'});
const writeSelect = () => screen.getByRole('combobox', {name: 'Write and delete tools'});

beforeAll(() => {
    Element.prototype.hasPointerCapture = vi.fn(() => false);
});

describe('McpToolPermissionsPanel', () => {
    it('shows the two groups with their number of tools and permission', () => {
        renderPanel();

        expect(readOnlySelect()).toHaveTextContent('Allow');
        expect(writeSelect()).toHaveTextContent('Ask first');
        expect(within(screen.getByRole('group', {name: 'Read-only tools'})).getByText('2')).toBeInTheDocument();
        expect(within(screen.getByRole('group', {name: 'Write and delete tools'})).getByText('1')).toBeInTheDocument();
    });

    it('sets the permission of one tool', async () => {
        const {onChange, user} = renderPanel();

        await user.click(screen.getByRole('combobox', {name: 'Create page'}));
        await user.click(screen.getByRole('option', {name: 'Block'}));

        expect(onChange).toHaveBeenCalledExactlyOnceWith({...permissions, toolPermissions: {'create-page': 'block'}});
    });

    it.each([
        ['FETCH', 'fetch'],
        ['create page', 'Create page'],
        ['finds', 'Search'],
    ])('narrows the tools by name, title and description: %s', async (searchText, toolLabel) => {
        const {user} = renderPanel();

        await user.type(screen.getByRole('searchbox', {name: 'Search tools'}), searchText);

        expect(screen.getByRole('combobox', {name: toolLabel})).toBeInTheDocument();
        expect(screen.getAllByRole('combobox')).toHaveLength(3);
    });

    it('changes a group without exceptions at once', async () => {
        const {onChange, user} = renderPanel();

        await user.click(writeSelect());
        await user.click(screen.getByRole('option', {name: 'Block'}));

        expect(onChange).toHaveBeenCalledExactlyOnceWith({
            ...permissions,
            toolPermissions: {},
            writeToolsPermission: 'block',
        });
    });

    it('asks before a group change clears exceptions', async () => {
        const {onChange, user} = renderPanel({
            parameters: {...permissions, toolPermissions: {'create-page': 'block', search: 'block'}},
        });

        await user.click(writeSelect());
        await user.click(screen.getByRole('option', {name: 'Allow'}));

        expect(onChange).not.toHaveBeenCalled();

        await user.click(within(screen.getByRole('alertdialog')).getByRole('button', {name: 'Cancel'}));

        expect(onChange).not.toHaveBeenCalled();
        expect(writeSelect()).toHaveTextContent('Ask first');

        await user.click(writeSelect());
        await user.click(screen.getByRole('option', {name: 'Allow'}));
        await user.click(within(screen.getByRole('alertdialog')).getByRole('button', {name: 'Change permission'}));

        expect(onChange).toHaveBeenCalledExactlyOnceWith({
            ...permissions,
            toolPermissions: {search: 'block'},
            writeToolsPermission: 'allow',
        });
    });

    it('offers no Ask first where no one can be asked', async () => {
        const {user} = renderPanel({
            askAvailable: false,
            parameters: {...permissions, writeToolsPermission: 'allow'},
        });

        await user.click(writeSelect());

        expect(screen.getAllByRole('option').map((option) => option.textContent)).toEqual(['Allow', 'Block']);
    });

    it('shows a saved Ask first where it is not offered', () => {
        renderPanel({askAvailable: false});

        expect(writeSelect()).toHaveTextContent('Ask first');
    });

    it('keeps the groups editable when the tools cannot be listed', async () => {
        const saved = {...permissions, toolPermissions: {'create-page': 'block'}};

        const {onChange, user} = renderPanel({
            error: 'The server did not answer.',
            parameters: saved,
            tools: undefined,
        });

        expect(screen.getByText('The server did not answer.')).toBeInTheDocument();

        await user.click(readOnlySelect());
        await user.click(screen.getByRole('option', {name: 'Block'}));

        expect(onChange).toHaveBeenCalledExactlyOnceWith({...saved, readOnlyToolsPermission: 'block'});
    });

    it('shows the notice above the list', () => {
        renderPanel({notice: <p>Not in a gate</p>});

        expect(screen.getByText('Not in a gate')).toBeInTheDocument();
    });

    it('offers to update the groups when the read-only tools of the server changed', async () => {
        const {onChange, user} = renderPanel({parameters: {...permissions, knownReadOnlyTools: ['search']}});

        await user.click(screen.getByRole('button', {name: 'Update groups'}));

        expect(onChange).toHaveBeenCalledExactlyOnceWith(permissions);
    });

    it('converts an older element only when the button is pressed', async () => {
        const {onChange, user} = renderPanel({
            gated: true,
            parameters: {toolFilterType: 'exclude', toolsToExclude: ['create-page']},
        });

        expect(screen.getByRole('combobox', {name: 'Tools'})).toHaveTextContent('Exclude');
        expect(screen.getByRole('checkbox', {name: 'Create page'})).toBeChecked();
        expect(screen.queryByRole('combobox', {name: 'Read-only tools'})).not.toBeInTheDocument();
        expect(onChange).not.toHaveBeenCalled();

        await user.click(screen.getByRole('button', {name: 'Set permissions per tool'}));

        expect(onChange).toHaveBeenCalledExactlyOnceWith({
            knownReadOnlyTools: ['search', 'fetch'],
            readOnlyToolsPermission: 'ask',
            toolFilterType: 'permissions',
            toolPermissions: {'create-page': 'block'},
            writeToolsPermission: 'ask',
        });
    });

    it('edits the tools of an older element, a saved tool the server no longer lists included', async () => {
        const {onChange, user} = renderPanel({
            parameters: {toolFilterType: 'include', toolsToInclude: ['gone']},
        });

        expect(screen.getByRole('checkbox', {name: 'gone'})).toBeChecked();

        await user.click(screen.getByRole('checkbox', {name: 'Search'}));

        expect(onChange).toHaveBeenCalledExactlyOnceWith({
            toolFilterType: 'include',
            toolsToInclude: ['gone', 'search'],
        });
    });
});
