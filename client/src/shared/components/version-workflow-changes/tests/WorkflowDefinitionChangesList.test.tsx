import {WorkflowNodeChangeKind, WorkflowNodeChangeTarget} from '@/shared/middleware/graphql';
import {render, screen, userEvent} from '@/shared/util/test-utils';
import {describe, expect, it} from 'vitest';

import WorkflowDefinitionChangesList from '../WorkflowDefinitionChangesList';

const changes = [
    {
        kind: WorkflowNodeChangeKind.Added,
        label: 'Send email',
        name: 'gmail_1',
        parentPath: 'loop_1',
        target: WorkflowNodeChangeTarget.Task,
        type: 'gmail/v1/sendEmail',
        valueChanges: [],
    },
    {
        kind: WorkflowNodeChangeKind.Modified,
        label: null,
        name: 'http_1',
        parentPath: null,
        target: WorkflowNodeChangeTarget.Task,
        type: 'http/v1/get',
        valueChanges: [
            {newValue: '"https://b"', oldValue: '"https://a"', path: 'parameters.url'},
            {newValue: '"x"', oldValue: null, path: 'parameters.header'},
            {newValue: null, oldValue: '"y"', path: 'parameters.body'},
        ],
    },
];

describe('WorkflowDefinitionChangesList', () => {
    it('renders a section per change with kind badge, name, type and parent path', () => {
        render(<WorkflowDefinitionChangesList changes={changes} />);

        expect(screen.getByText('Added')).toBeInTheDocument();
        expect(screen.getByText('Modified')).toBeInTheDocument();
        expect(screen.getByText('Send email')).toBeInTheDocument();
        expect(screen.getByText('http_1')).toBeInTheDocument();
        expect(screen.getByText('gmail/v1/sendEmail')).toBeInTheDocument();
        expect(screen.getByText('in loop_1')).toBeInTheDocument();
    });

    it('renders value changes with old and new values and a dash for missing sides', () => {
        render(<WorkflowDefinitionChangesList changes={changes} />);

        expect(screen.getByText('parameters.url')).toBeInTheDocument();
        expect(screen.getByText('"https://a" → "https://b"')).toBeInTheDocument();
        expect(screen.getByText('— → "x"')).toBeInTheDocument();
        expect(screen.getByText('"y" → —')).toBeInTheDocument();
    });

    it('shows the text as it is when nobody confirms it', () => {
        const ordinaryText =
            '\u26A0\uFE0F Done \u0645\u06CC\u200C\u0631\u0648\u0645 \u0915\u094D\u200D\u0937 10\u00A0km';

        render(
            <WorkflowDefinitionChangesList
                changes={[
                    {
                        ...changes[0],
                        label: ordinaryText,
                        parentPath: `parent ${ordinaryText}`,
                        type: `type ${ordinaryText}`,
                        valueChanges: [
                            {newValue: ordinaryText, oldValue: null, path: `path ${ordinaryText}`},
                            {newValue: ordinaryText.repeat(10), oldValue: null, path: 'long'},
                        ],
                    },
                ]}
            />
        );

        const getTexts = (selector: string) =>
            [...document.querySelectorAll(selector)].map((element) => element.textContent);

        expect(getTexts('section > div > span')).toEqual([
            ordinaryText,
            `type ${ordinaryText}`,
            `in parent ${ordinaryText}`,
        ]);
        expect(getTexts('dt')).toEqual([`path ${ordinaryText}`, 'long']);
        expect(getTexts('dd')[0]).toBe(`\u2014 \u2192 ${ordinaryText}`);
        expect(document.body).not.toHaveTextContent('<U+');
        expect(document.querySelector('dd')).not.toHaveClass('whitespace-pre-wrap');
    });

    it('shows hidden characters of names, paths and values and keeps line breaks in text to confirm', () => {
        render(
            <WorkflowDefinitionChangesList
                changes={[
                    {
                        ...changes[0],
                        label: 'Send\u202E email',
                        parentPath: 'loop\u200B_1',
                        type: 'gmail\u2066/v1',
                        valueChanges: [{newValue: 'b\u202E\nc', oldValue: 'a\u200B', path: 'parameters.\u2067to'}],
                    },
                    {...changes[1], name: 'http\u202E_1', valueChanges: []},
                ]}
                showHiddenCharacters
            />
        );

        expect(screen.getByText('Send<U+202E> email')).toBeInTheDocument();
        expect(screen.getByText('in loop<U+200B>_1')).toBeInTheDocument();
        expect(screen.getByText('gmail<U+2066>/v1')).toBeInTheDocument();
        expect(screen.getByText('parameters.<U+2067>to')).toBeInTheDocument();
        expect(screen.getByText('http<U+202E>_1')).toBeInTheDocument();

        const value = screen.getByText(/^a<U\+200B> → b<U\+202E>/);

        expect(value.textContent).toBe('a<U+200B> → b<U+202E>\nc');
        expect(value).toHaveClass('whitespace-pre-wrap');
    });

    it('never cuts the marker of a hidden character in a collapsed value', () => {
        render(
            <WorkflowDefinitionChangesList
                changes={[
                    {
                        ...changes[1],
                        valueChanges: [
                            {newValue: `${'a'.repeat(155)}\u202E${'b'.repeat(50)}`, oldValue: null, path: 'metadata'},
                        ],
                    },
                ]}
                showHiddenCharacters
            />
        );

        expect(screen.getByText(/^— → a+<U\+202E>…$/)).toBeInTheDocument();
    });

    it('collapses a long value and expands it on demand', async () => {
        const longValue = `"${'a'.repeat(300)}"`;

        render(
            <WorkflowDefinitionChangesList
                changes={[
                    {
                        ...changes[1],
                        valueChanges: [{newValue: longValue, oldValue: null, path: 'metadata'}],
                    },
                ]}
            />
        );

        expect(screen.queryByText(`— → ${longValue}`)).not.toBeInTheDocument();
        expect(screen.getByText(/^— → "a+…$/)).toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: 'Show more'}));

        expect(screen.getByText(`— → ${longValue}`)).toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', {name: 'Show less'}));

        expect(screen.getByText(/^— → "a+…$/)).toBeInTheDocument();
    });

    it('renders the empty state', () => {
        render(<WorkflowDefinitionChangesList changes={[]} />);

        expect(screen.getByText('No structural changes.')).toBeInTheDocument();
    });

    it('titles a workflow-level change as Workflow', () => {
        render(
            <WorkflowDefinitionChangesList
                changes={[
                    {
                        kind: WorkflowNodeChangeKind.Modified,
                        label: null,
                        name: null,
                        parentPath: null,
                        target: WorkflowNodeChangeTarget.Workflow,
                        type: null,
                        valueChanges: [{newValue: '"New"', oldValue: '"Old"', path: 'label'}],
                    },
                ]}
            />
        );

        expect(screen.getByText('Workflow')).toBeInTheDocument();
        expect(screen.getByText('"Old" → "New"')).toBeInTheDocument();
    });
});
