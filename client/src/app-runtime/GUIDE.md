# Writing a ByteChef app

Write one file, `App.tsx`: a React component exported as default. It runs in a web worker, so there is no `window`,
`document`, `localStorage`, `alert`, `confirm`, `fetch` or CSS import. Only these imports exist:

    import {useState} from 'react';                  // any React hook
    import {Page, Button, useTable} from '@bytechef/app';

You may also use plain elements (`div`, `h2`, `ul`, `table`, `form`, `input`, `select` and so on; no `img`, `iframe`,
`script` or `svg`) with a `style` object. `className`, Tailwind and `dangerouslySetInnerHTML` have no effect. Inputs
take no `type="password"`, `pattern` or `autoComplete`.

Events work as in React: `onClick`, `onChange`, `onInput`, `onSubmit`, `onKeyDown`, `onFocus`, `onBlur`, `onDoubleClick`.
An event has `type`, `target` (`value`, `checked`, `name`, `id`, `type`), `stopPropagation()` and, for `onKeyDown`, `key`,
`shiftKey`, `ctrlKey` and `metaKey`. A form never leaves the page, and `preventDefault()` does nothing. There are no
hover, pointer or drag events.

Use controlled inputs. A `ref` to an element or to `Input`, `Textarea`, `Select`, `Checkbox` or `Button` has only
`focus()` and `scrollIntoView()`; it can't read a value.

## Data

`useTable(key, {filter, sort, limit, offset})` returns `{rows, total, isLoading, error, reload, insert(values),
update(id, values), remove(id)}`.

- `rows` is the current page, `total` the number of rows that match the filter. `isLoading` is true until the first
  answer; a later reload keeps the old rows on screen until the new ones arrive.
- `error` is `null` or an `Error` from loading the rows. Show `error.message`, not `error` itself.
- `filter`: `{column: value}` or `{column: {contains | ne | gt | gte | lt | lte: value}}`; all must match. `contains` works
  on text columns and ignores upper and lower case. `{column: null}` finds rows without a value and `{column: {ne: null}}`
  rows with one. A column that is `undefined` is left out, and so is `contains`, `gt`, `gte`, `lt` or `lte` with nothing to
  compare, such as an empty search field.
- `sort`: `{column, direction: 'asc' | 'desc'}`. `limit` is 50 by default; the server refuses a `limit` below 1 or above 200.
- `insert`, `update` and `remove` return promises. They reload the rows once and then resolve: `insert` and `update` with
  the stored row, or only its `id` if the app may not read the table. They reject with an `Error` when the server refuses
  the write, so catch it and show its message.
- A table lists its writable columns. Send only those in `insert` and `update`; the server sets the others, and a write
  naming any other column is refused with an error.
- Every row has an `id`. Pass it back as you received it. Use only operations listed for the table. If the app may not
  read a table, `rows` stays empty and `error` says so.
- If a table has an owner column, the server fills it and returns only the person's own rows. Never set it.
- Dates are text: `2026-12-16` for a date, `2026-12-16T23:30:00Z` in UTC for a date and time.
- A number, in a row or in a workflow's output, is a number, or text when JavaScript can't hold it exactly, such as
  `'1234567890.123456789'`. One column can hold both, and an `id` can be either. Use `Number(row.amount)` to calculate.

`useWorkflow(key)` returns `{run(input), data, error, isRunning}`. `input` is an object. `run` resolves with the workflow's
output, however long it takes, or with `{status: 'WAITING', runId}` when a person has to decide first; the app can't
follow the run after that. It rejects with an `Error` when the run fails or is cancelled. `data` and `error` (`null` or
an `Error`) are those of the last run. Call `useWorkflow` in a component that stays on screen: when the component is
removed, a run that still goes on is no longer followed and its promise never settles.

`useUser()` returns `{id, login, name}`.

An app that makes more than 20 calls in one second is stopped. Every write counts twice, because it also reloads the
rows. Don't write many rows at once.

## Components

- `Page {title, description?, actions?}`, `Card {title?, actions?}`, `Stack {gap?}`, `Row {gap?}`, `Columns {count?}`
- `Button {variant?: 'primary' | 'secondary' | 'danger' | 'ghost', type?, disabled?, onClick?}`
- `Form {onSubmit}`: calls `onSubmit` when the person submits and the required fields are filled
- `Input`, `Textarea`: `{label, value, onChange, type?, required?, error?, hint?, placeholder?, ...}`
- `Select {label, options: (string | {label, value})[], value, onChange, placeholder?}`. `event.target.value` is always text.
- `Checkbox {label, checked, onChange}`. `onChange` always receives an event, as in React.
- `Table {columns: {key, title, align?, render?(row)}[], rows, rowKey?, empty?, onRowClick?(row)}`
- `Badge {tone?: 'neutral' | 'info' | 'success' | 'warning' | 'error'}`,
  `Alert {tone?: 'info' | 'success' | 'warning' | 'error', title?}`
- `Dialog {open, title, onClose, actions?}`, `Tabs {tabs: {label, value}[], value, onChange(value)}`, `Stat {label, value}`,
  `Spinner {label?}`
