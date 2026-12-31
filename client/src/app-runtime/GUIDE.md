# Writing a ByteChef app

Write one file, `App.tsx`: a React component exported as default. It runs in a web worker, so there is no `window`,
`document`, `localStorage`, `alert`, `confirm`, `fetch` or CSS import. Only these imports exist:

    import {useState} from 'react';                  // any React hook
    import {Page, Button, useTable} from '@bytechef/app';

You may also use plain elements (`div`, `h2`, `ul`, `table`, `form`, `input`, `select` and so on; no `img`, `iframe`,
`script` or `svg`) with a `style` object. `a` has no `href`; use `Link`. `className`, Tailwind and
`dangerouslySetInnerHTML` have no effect. Inputs take no `type="password"`, `pattern` or `autoComplete`. Styles take no
shadows, filters, transforms, gradients, transitions, animations, `aspectRatio`, `font` shorthand or CSS variables.
Margins and paddings take no percentages. `inherit`, `initial` and `unset` work for colors and text, not for sizes,
borders, `display`, `position` or `overflow`.

An app is stopped when it draws too much: more than 5,000 elements, more than 500,000 characters in its texts, attributes
and fields, more than 10,000 in one `option`, or drawing that keeps the computer busy for seconds. Show long lists in
pages. Layouts inside layouts count too: each grid or `Columns` makes everything in it about six times as expensive, each
flex box, table, `Stack`, `Row` or `Card` about two and a half times, and sizes in percent add to it. Put at most two
`Columns` inside each other. A `select` can't hold another one.

Text is shown exactly as you send it. Only a text with more than 30,000 characters without a space or line break is
replaced by "This text is too long to show." Texts and inline elements next to each other count as one text. A block, a
badge and each element directly inside a grid or flex box, such as `Columns`, `Row` or `Stack`, start a new one. Texts in
a `textarea` or `select` are never replaced. An app that uses more than 5,000 different characters above U+FFFF, such as
emoji and rare Chinese characters, is stopped.

A field takes at most 100,000 characters from a person: typing, pasting or dropping more inserts nothing, and the field
stays editable. A field that gets a longer text from the app can only be read.

A grid can have 60 columns and 60 rows in its template, and a cell can span 60 columns. `gridAutoFlow` takes no `dense`.

Events work as in React: `onClick`, `onChange`, `onInput`, `onSubmit`, `onKeyDown`, `onFocus`, `onBlur`, `onDoubleClick`.
An event has `type`, `target` (`value`, `checked`, `name`, `id`, `type`), `stopPropagation()` and, for `onKeyDown`, `key`,
`shiftKey`, `ctrlKey` and `metaKey`. A form never leaves the page, and `preventDefault()` does nothing. There are no
hover, pointer or drag events. Use `onSubmit`; a function as a form's `action` has no effect.

Use controlled inputs. A `ref` to an element or to `Input`, `Textarea`, `Select`, `Checkbox` or `Button` has only
`focus()` and `scrollIntoView()`; it can't read a value.

## Data

`useTable(key, {filter, sort, limit, offset})` returns `{rows, total, isLoading, error, reload, insert(values),
update(id, values), remove(id), loadAll()}`.

- `rows` is the current page, `total` the number of rows that match the filter. `isLoading` is true until the first
  answer; a later reload keeps the old rows on screen until the new ones arrive. Another `key` starts again without rows.
- `error` is `null` or an `Error` from loading the rows. Show `error.message`, not `error` itself.
- `filter`: `{column: value}` or `{column: {contains | ne | gt | gte | lt | lte: value}}`; all must match. `contains` works
  on text columns and ignores upper and lower case. `{column: null}` and `{column: ''}` find rows without a value;
  `{column: {ne: null}}` and `{column: {ne: ''}}` find rows with one. A column that is `undefined` is left out, and so is
  `contains`, `gt`, `gte`, `lt` or `lte` with nothing to compare, such as an empty search field. For an "All" option whose
  value is `''`, write `{status: status || undefined}`; `{status}` would find only the rows without a status.
- Options must stay the same from one render to the next until something really changes. `new Date()` or `Date.now()` in
  the component body makes new options on every render, so the rows load again and again. Keep such a value in state or
  `useMemo`: `const [now] = useState(() => new Date().toISOString())`. After ten such reloads in a row the app gets an
  error and loads the rows only every two seconds.
- `sort`: `{column, direction: 'asc' | 'desc'}`. `limit` is 50 by default; the server refuses a `limit` below 1 or above 200.
- `loadAll()` resolves with every row that matches the filter, in the order of `sort`, whatever `limit` and `offset` are; it
  changes nothing on screen. It rejects when more than 5,000 rows match. Use it for a file:
  `getContent={async () => ({columns: ['item', 'status'], rows: await requests.loadAll()})}`.
- `insert`, `update` and `remove` return promises. They reload the rows of every `useTable` with the same key that is on
  screen, whatever its options, and then resolve, so don't call `reload` after them. Writes share one reload only when
  they end within about a second of each other. Don't write in an effect that depends on `rows`: each write loads the rows
  again, which runs the effect again. `insert` and `update` resolve with the stored row, or only its `id` if the app may
  not read the table. All three reject with an `Error` when the server refuses the write, so catch it and show its
  message.
- A table lists its writable columns. Send only those in `insert` and `update`; the server sets the others, and a write
  naming any other column is refused with an error.
- Column names are lower case, and rows carry them that way: a column made as `createdAt` is `row.createdat`. A filter, a
  sort or a write that names it in another case is refused with an error that gives the right name.
- A table lists the columns the app uses. Rows carry only those and `id`, and a filter or a sort may name only those.
- Every row has an `id`. Pass it back as you received it. Use only operations listed for the table. If the app may not
  read a table, `rows` stays empty and `error` says so.
- If a table has an owner column, the server fills it and returns only the person's own rows. Never set it.
- Dates are text: `2026-12-16` for a date, `2026-12-16T23:30:00Z` in UTC for a date and time.
- A number, in a row or in a workflow's output, is a number, or text when JavaScript can't hold it exactly, such as
  `'1234567890.123456789'`. One column can hold both, and an `id` can be either. Use `Number(row.amount)` to calculate.

A link column holds a row of another table, or `null`:
`customer: {id: 3, label: 'smith', values: {city: 'berlin'}}`. Show `row.customer?.label`; `values` has only the columns
listed for the link. `LinkSelect` lets a person choose the row. It works only for a link the app may write
(`writable`), also in a filter.

    <LinkSelect tableKey="requests" column="customer" label="Customer" required
        value={customer} onChange={(id, option) => setCustomer(option)} />

- `tableKey` and `column` name the table with the link and its column, not the linked table. Search,
  loading and errors are built in. `option` is an object like `row.customer`, or `null`.
- Pass `row.customer` as `value`, not only its id: an id outside of the choices shows as "Entry 3".
- Write its `id` or the object itself: `insert({customer})`. `null` removes the link.
- Filter by `{customer: row.customer}`, `{customer: {ne: row.customer}}` or `null`; other comparisons are refused.
  Rows can't be sorted by a link.
- `groupBy: 'customer'` in `useSummary` gives groups with `customer` (the label) and `customerId`. Labels can be equal,
  so use `customerId` as the key. No measure or other grouping may have that name.
- After a write to the linked table, `useTable` shows a changed label only after `reload()`.
- The server can refuse to remove a row that others link to. Show the message.

`useSummary(key, {filter, groupBy, measures, sort, limit})` returns `{groups, isTruncated, isLoading, error, reload,
timeZone}`. Use it for totals; never add up `rows`, which hold one page. It needs READ on the table (operation `rows`).

    const perMonth = useSummary('requests', {
        groupBy: [{column: 'created', unit: 'month'}, 'status'],
        measures: {total: 'count', cost: {sum: 'amount'}},
    });  // groups: [{created: '2026-12-01', status: 'open', total: 12, cost: 12.5}]

- `filter` works as in `useTable`. `groupBy`: at most two. `unit`: `day`, `week`, `month`, `quarter`, `year`.
  `measures`: at most five. A measure is `'count'` or `{average | max | min | sum: column}`. `sort.column` is a group
  column or a measure.
- Without `groupBy` there is one group: `groups[0]?.total`. `groups` is empty until the first answer.
  While a new filter loads, `groups` are the old ones and `isLoading` is true: keep the inputs of a filter outside what you
  replace while loading.
- Dates are the first day of the period in the person's zone, but `filter` values on a date and time are UTC. Periods
  without rows are missing. `null` is the group without a value. `count` and `sum` are 0 without rows. A `sum` can be text
  when JavaScript can't hold it exactly. An average has at most 15 significant digits.
- `limit` is 100 by default, at most 500. `isTruncated`: groups are missing, the oldest ones when the first grouping is a
  date and there is no `sort`.
- Totals follow a moment after a write.
- Show `timeZone` only when it differs from `Intl.DateTimeFormat().resolvedOptions().timeZone`. A chart with `summary`
  says it itself.

`useWorkflow(key)` returns `{run(input), data, error, isRunning}`. `input` is an object. `run` resolves with the workflow's
output, however long it takes, or with `{status: 'WAITING', runId}` when a person has to decide first; the app can't
follow the run after that. It rejects with an `Error` when the run fails or is cancelled. `data` and `error` (`null` or
an `Error`) are those of the last run. `onClick={workflow.run}` runs it without input; to send input, write
`onClick={() => workflow.run({id: row.id})}`. Call `useWorkflow` in a component that stays on screen: when the component is
removed, a run that still goes on is no longer followed and its promise never settles.

`useChatAnswered(callback)` returns nothing. It calls `callback` when an answer in the app's `Chat` has ended, with nothing
from the answer: `useChatAnswered(() => orders.reload())`.

`openChat({draft?})` opens the app's `Chat` when the person has closed it, and puts `draft` into its empty message box:
`onClick={() => openChat({draft: 'What happened to order 42?'})}`. `draft` has at most 200 characters on one line. The person sends it
or not; the app can't send it. Text that the person has already typed stays. A `Chat` must be on the page, or appear with
the same click.

`useUser()` returns `{id, login, name}`.

Calls are paced: at most 20 start in one second and 4 run at the same time, the others wait their turn. An app with more
than 100 waiting calls is stopped, so write many rows in groups of at most 50 and wait for each group. The server takes
600 calls a minute from one person in one app. Above that a call waits as long as the server asks, up to a minute, and
is tried again three times before it fails. One call can send at most 1 MB and 100,000 values, and the same object or
list only once; copy it to send it twice.

## Files

A File column holds one file or `null`: `photo: {id: 5, name: 'desk.jpg', size: 81234, type: 'image/jpeg', isPicture: true}`.

    function App() {
        const {insert} = useTable('requests');
        const [photo, setPhoto] = useState(null);
        const [text, setText] = useState('');

        const save = async () => {
            setText('Saving');
            try {
                await insert({photo});
                setPhoto(null);
                setText('Saved');
            } catch (error) {
                setText(error.message);
            }
        };

        return <Form onSubmit={save}>
            <FileInput tableKey="requests" column="photo" label="Photo" pictures value={photo} onChange={setPhoto}
                disabled={text === 'Saving'} />
            <Button type="submit">Save</Button>
            <p role="status">{text}</p>
        </Form>;
    }

In a list:

    {row.photo?.isPicture &&
        <Picture tableKey="requests" column="photo" rowId={row.id} file={row.photo} alt="Photo" size="small" />}
    {row.photo && <FileButton tableKey="requests" column="photo" rowId={row.id}>Save {row.photo.name}</FileButton>}

- `value` is `null`, `row.photo` or what `onChange` gave: save it as is. `null` clears the cell. Set it to `null` after an
  insert. Give edit forms `key={row.id}`.
- Save rows with files from a `Form`. Write the row with the file before awaiting anything else.
- While a file uploads, every `insert` and `update` of its table is rejected; after a failure every `insert`, and an
  `update` only if it names the column. So always send the column, even as `null`, and show the error.
- `pictures` takes JPEG, PNG and WebP. Photos shrink and lose animation: scans belong in a PDF.
- Filter files only by `null` or `{ne: null}`, never sort by them; your code can't create or read files.
- `Picture` and `FileButton` need a saved row. Only 500 pictures show at once.

## Components

- `Page {title, description?, actions?}`, `Card {title?, actions?}`, `Stack {gap?}`, `Row {gap?}`, `Columns {count?}`
- `AppIcon {size?: 'small' | 'medium' | 'large'}`: the app's icon, which only people upload, as a logo inside the
  title: `<Page title={<><AppIcon /> Requests</>}>` or `<h2><AppIcon /> Requests</h2>`. Decorative; shows nothing without
  an icon.
- `Button {variant?: 'primary' | 'secondary' | 'danger' | 'ghost', type?, disabled?, onClick?}`
- `Link {href}`: opens an outside page after the person confirms it. `href` is a full address (`https:`, `http:`,
  `mailto:`), never a page of the app. A link to ByteChef doesn't open; anything that isn't a full address is shown as
  text.
- `DownloadButton {fileName, getContent, variant?, disabled?}`: `getContent` returns, or resolves with,
  `{rows, columns: (string | {key, title})[]}` for a CSV file or `{text}`, a string such as `JSON.stringify(rows)`, for
  `.txt` and `.json`; the person then saves the file in ByteChef's bar. At most 5,000 rows, 50 columns and 5 MB. The
  button shows an error itself. With `rows` of `useTable` the bar says that rows are missing when the page doesn't hold
  them all; use `loadAll()`.
- `Form {onSubmit}`: calls `onSubmit` when the person submits and the required fields are filled
- `Input`, `Textarea`: `{label, value, onChange, type?, required?, error?, hint?, placeholder?, ...}`
- `Select {label, options: (string | {label, value})[], value, onChange, placeholder?}`. `event.target.value` is always text.
- `LinkSelect {tableKey, column, label, value, onChange(id, option), required?, disabled?, hint?, error?}`
- `FileInput {tableKey, column, label, value, onChange(file), pictures?, required?, disabled?, hint?, error?}`
- `Picture {tableKey, column, rowId, file, alt, size?: 'small' | 'medium' | 'large'}`
- `FileButton {tableKey, column, rowId, variant?, disabled?}`
- `Checkbox {label, checked, onChange}`. `onChange` always receives an event, as in React.
- `Table {columns: {key, title, align?, render?(row)}[], rows, rowKey?, empty?, onRowClick?(row)}`
- `Badge {tone?: 'neutral' | 'info' | 'success' | 'warning' | 'error'}`,
  `Alert {tone?: 'info' | 'success' | 'warning' | 'error', title?}`
- `Dialog {open, title, onClose, actions?}`, `Tabs {tabs: {label, value}[], value, onChange(value)}`, `Stat {label, value}`,
  `Spinner {label?}`
- `Chat {agent, side?: 'left' | 'right' | 'full', width?, suggestions?}`: shows ByteChef's chat with one of the app's agents beside
  the app, drawn by ByteChef and not by your code. Write it once, anywhere in the page.
    - `agent` is the key of an agent the app may use. Never build a chat from inputs and lists.
    - `side` is `'left'` by default. Use `'full'` only when the chat is the whole app. `width` is the share of the page in
      percent, 25 to 75, 40 by default. The person can change the width and close the chat, and a button above the app
      opens it again. Don't build your own button to close it.
    - `suggestions` are up to 4 first questions of at most 200 characters on one line.
    - The app can't read, write or press anything in the chat. Reload tables the agent changes with `useChatAnswered`.
    - A person can attach pictures, text files and CSV files to a message. The app gets none of them; for files in the app's own
      data use a file column.
    - Show one chat at a time. An agent that needs an approval or asks a question is stopped there for now.
- `Chart {type: 'bar' | 'line' | 'pie', summary | data, x, series: {key, label}[], splitBy?, title, format?}`: `x` is the
  column with the categories, each `key` a measure or a column with numbers.

      const perMonth = useSummary('requests', {
          groupBy: {column: 'created', unit: 'month'},
          measures: {total: 'count'},
      });

      <Chart type="bar" title="Requests per month" summary={perMonth} x="created"
          series={[{key: 'total', label: 'Requests'}]} />

    - Pass the whole result of `useSummary` as `summary`, unchanged. The chart then adds missing periods, unless
      sorted by a measure, and says when groups are missing, it loads, fails or has no rows.
    - `data` is your own small list, one row per `x` (and `splitBy`), `[]` until you have it; never the rows of
      `useTable`, one page. Rows you calculate from `groups`, such as a share for `'percent'`, are `data` too: add
      missing periods and show `isLoading`, `error` and `isTruncated` yourself.
    - `title` is required and stands above the chart; its card needs none.
    - `splitBy` is the other column of `groupBy`, with one series per value. With it, and in a pie, `series` has one
      entry. A pie needs all groups; show a top list as bars.
    - `format` is `'number'`, `'percent'` (0.25 is 25%) or a currency code like `'EUR'`.
    - For a chart per day, or with `splitBy`, set `limit: 500`; 100 is the default.
    - Put charts in cards or columns. A chart has no click events.
