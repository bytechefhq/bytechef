# ByteChef app

A TanStack Start app that calls ByteChef — actions, tools, workflows and HTTP through the connections it needs — with
one app key. Third-party systems are reached only through ByteChef; this app holds no vendor credentials.

## Run

Requires Node.js 22.18 or newer (24 recommended): the development server fails on older Node.js 22 releases.

1. Run `bytechef automation app create --project <id or name> --name my-app --env-file .env.local` here (it creates
   the app in that project, in ByteChef's DEVELOPMENT environment, and the project when no project has that name, and
   writes `BYTECHEF_URL` and the key of the app's preview into `.env.local`), then
   `bytechef automation app link --app-id <id>` (it writes the app's id and the preview's instance id into
   `.bytechef/app.json`; see `AGENTS.md`). The app ships only with the project it is in: the first
   `bytechef automation workflow apply` takes `--project-id <id>`, the project id `app create` printed, and an app
   whose workflows are code workflows is created after their first `bytechef automation project deploy`, with
   `--project <id>`. Or, without the CLI, copy `.env.example` to `.env.local` and set both, taking the key from
   the **Preview** tab of the app in ByteChef (**Create Development key**, or **Rotate Development key** when it has one).
   The shell environment wins over
   `.env.local`: an exported `BYTECHEF_APP_KEY` replaces the file's value. The scaffolder also wrote a random
   `BYTECHEF_SESSION_SECRET` into `.env.local`; if you copied `.env.example`, set it yourself
   (`openssl rand -base64 48`). It seals the session cookie of signed-in users, stays on the server and is never
   committed.
   Users sign in to the preview through `http://localhost:3000/auth/callback`, so keep the development server on port
   3000; there is no URL to set.
   On a local ByteChef server, sign-in redirects to the dev `public-url` (`http://127.0.0.1:5173`, the Studio client dev
   server), so that client dev server must be running.
2. `npm run dev` — in development the home page lists what this app may call and lets you try an action.
3. `npm run -s bytechef:status` — the same, as JSON (for scripts and coding agents).

## Sign-in

Whether users sign in is set on the app instance in ByteChef, not in this code (`userAuthMode` in
`npm run -s bytechef:status`): with `REQUIRED` a visitor is sent to sign in first, with `OPTIONAL` pages render with or
without a user and offer a Sign in link, and with `NONE` nothing changes. `src/start.ts` registers the SDK's request
middleware (a CSRF check for server functions, then sign-in), and `src/routes/auth/` holds the login, callback and
logout routes; server functions read the user from `context.user`. Sign-out clears this app's session only; it does
not revoke the user's tokens. Behind a reverse proxy, set `APP_URL` to the app's public URL so the callback address
and the cookie's `Secure` flag are right; it must be an absolute URL with scheme, such as `https://crm.example.com`, and
an invalid value makes every request fail. See `AGENTS.md` for the rules.

The app needs ByteChef reachable to serve pages: the SDK reads the app's settings on every request, cached for about 60
seconds, and when ByteChef is unreachable and the cache is cold, pages answer 500 in every sign-in mode, `NONE`
included.

## Files

A File column of a data table holds a photo or a document per row. `src/components/files/` has a field to add a file
(`FileInput`), a picture (`Picture`) and a button that downloads a file (`FileButton`). The bytes go through two routes in
`src/routes/api/files/`, so the app key stays on the server. The routes open only the columns that `src/server/files.ts`
names. That list is empty in a new app, so both routes answer 404 until you decide, for each column, who may add files and
who may open them. "Files of a row" in `AGENTS.md` shows the whole way from the need to the page.

- A row id is easy to guess, so a page that hides a row does not protect its file. For a table without an owner column,
  `mayRead` checks each row; `everyRow` opens the files of all rows.
- Only signed-in people can add files. Visitors can open files only in a column with `visitors: true`.
- A file has up to 10 MB unless your ByteChef sets another limit, and up to 4 MB on Vercel, where a function takes no more
  than 4.5 MB. `maxFileSizeBytes` in `src/server/files.ts` replaces the 4 MB. A higher value helps only when the host takes
  such files, and never goes above the limit of your ByteChef.
- Each file is in the memory of this server while it passes, up to about 600 MB when many people send and open files of
  10 MB at once.
- Set `APP_URL` behind a reverse proxy that changes the host, or the routes refuse every upload and read. While it is set,
  a preview deployment under another address refuses them too.
- When a browser goes away during an upload, the log of the app shows `Error: aborted`. Nothing is wrong then.

## Chat

`src/components/chat/` has a finished chat with an agent of ByteChef. The messages go through the route
`src/routes/api/chat/$.ts`, which opens only the agents that `src/server/chat.ts` names. That list is empty in a new app. Everybody
who can sign in to the app can talk to every agent in the list. `AGENTS.md` shows how to add one ("A chat with an agent").

Each running answer keeps one request open per tab: up to 200 for one process, and 5 for one person.

## Dependencies

`package-lock.json` locks every dependency, direct and transitive, so each npm install of this app gets the versions
it was tested with; commit it. It does not list `@bytechef/app` until the first install adds it, so if the app was
scaffolded with `--no-install`, run `npm install` once before deploying (the Docker build's `npm ci` needs the
complete lockfile). An app scaffolded for pnpm, yarn or bun has no `package-lock.json`: those package managers
resolve the transitive dependencies afresh.

## Workflows

The ByteChef workflows behind the app's API endpoints, schedules and background runs are files in this repository,
under `bytechef/workflows/`, and the repository is their source of truth: change a file, then apply it to ByteChef's
DEVELOPMENT environment with the `bytechef` CLI. A visual workflow is applied with
`bytechef automation workflow apply bytechef/workflows/<project>` (the first time with `--project-id <id>`, the app's
project) and published with
`bytechef automation project publish bytechef/workflows/<project>`; a code workflow is deployed with
`bytechef automation project deploy`. `bytechef/workflows/README.md` describes the files. Commit them, but never
`.bytechef/applied.json`, this checkout's apply state (`.gitignore` already leaves it out). See `AGENTS.md` for the
loop.

## Check

`npm run check` typechecks, builds, and verifies that no secret reached the browser bundle (the app key,
`BYTECHEF_SESSION_SECRET` and the session cookie names), that no development-only server function was compiled, and
that the public ready-made server functions from `@bytechef/app/tanstack-start/server-fns` are not in the build. If
you do want those, set `"bytechef": {"allowReadyMadeServerFns": true}` in `package.json`; the check then prints a
warning instead of failing. Run it before every deploy. A Vercel deploy runs it for you (`vercel.json` sets it as the
build command) and the Docker build runs the leak check; anywhere else, run it yourself.

## Deploy

The production build shows a placeholder page until you replace `src/routes/index.tsx`; the development overview
and "Try it" are never part of a production build.

- **Vercel:** `vercel env add BYTECHEF_URL production`, `vercel env add BYTECHEF_APP_KEY production`,
  `vercel env add BYTECHEF_SESSION_SECRET production`, and `vercel env add APP_URL production` with the app's public
  address (an absolute URL such as `https://crm.example.com`) when it is reached through a custom domain, then
  `vercel deploy --prod`. Reach the app only through the origin of `APP_URL`. The build runs `npm run check`, so a leak
  or a development-only build fails the deploy.
- **Docker:** `docker build -t my-app .` then
  `docker run -e BYTECHEF_URL=https://… -e BYTECHEF_APP_KEY=… -e BYTECHEF_SESSION_SECRET=… -p 3000:3000 my-app`
  (add `-e APP_URL=https://…` behind a reverse proxy). The image is `node:24-alpine`
  and installs with `npm ci`; if the lockfile was written by an npm version whose `npm ci` it does not satisfy, the
  build prints `package-lock.json does not match this npm version` and falls back to `npm install`, which keeps the
  locked versions.
- After rotating the key in ByteChef, update the host's variable and redeploy.
- The URL of the app in its project deployment must be the app's public URL: sign-in returns to
  `<that URL>/auth/callback`, and until it is set `/auth/login` answers 503 saying so. Set it in ByteChef or with
  `bytechef automation app instance update --app-id <id> --project-deployment <id> --url <url>`.

### Tell ByteChef about the deployment

The app ships with its project: publishing the project writes the app's version, with the accepted commit
of its draft (`bytechef automation app commit set --sha <full sha> --ref <branch>`, or `--app-commit <full sha>` and
`--app-ref <branch>` on `bytechef automation project publish`; accept the app's needs first),
and deploying the project creates the app's instance there. A person confirms the app's needs in that deployment and
switches the app on, on the **Apps** tab of the deployment. Every command below needs a profile (`--profile`, or
`--host` and `--token`) and addresses an app instance: from the linked directory in DEVELOPMENT, or with `--app-id` and
`--project-deployment`, which every other environment needs. `list` and `status` work in every environment; so do the
release commands, with `APP_DEPLOY` in that environment.

- **Record what CI released** (any host): `bytechef automation app release record --app-id <id>
  --project-deployment <id> --commit <sha> --url <url>`. List the releases with `bytechef automation app release list`.
- **Connect the host:** open the app on the **Apps** tab of the project deployment. A new app starts with the hosting
  target Self-hosted; set Vercel with **Edit** first when Vercel hosts it. Then set the connection and the settings under
  **Deployment settings** (a Vercel instance needs a Vercel connection and `projectId` and `repository`; a self-hosted instance needs an HTTP
  Client connection and `deployUrl`; the CLI sets them with `bytechef automation app instance deployment-settings set
  --app-id <id> --project-deployment <id> --connection-id <id> --setting key=value`). `release cancel` stops a release
  in progress and `release retry` releases the deployed version again.
- **Self-hosted without writing an endpoint:** `npm run deploy-agent` runs the reference deploy agent
  (`scripts/deploy-agent.mjs`, one app on one machine). Set `DEPLOY_AGENT_TOKEN` (at least 32 characters) and
  `DEPLOY_COMMAND`, put it behind HTTPS, and use its URL as the instance's `deployUrl`; `AGENTS.md` describes the rest.

### Reaching people

Members of the instance's workspace open a deployed app from the App Portal in ByteChef. An administrator turns on
"Show in App Portal" on the app. The app must be active, switched on in a project deployment that is on, and have a URL
there. The portal lists only apps the
member may use, so who can open the app follows the instance's visibility and the `APP_USE` scope.

See `AGENTS.md` for how features are built.
