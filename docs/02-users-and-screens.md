# Phase 2: Users and Screens

**Goal:** companies sign in, manage their work sites, and see everything on a live map.

**Skills:** Spring Security, JWT, roles, multi-tenancy, React, TypeScript.

> **Since phase 7,** the backend is five services. Accounts and sites are in `core`. The [phase 7 guide](07-microservices.md) explains the split.

## 1. Run it

Open OrbStack, then use two terminals.

Terminal 1, from the project's main folder:

```bash
docker compose up -d --build
```

Terminal 2:

```bash
cd frontend
npm install        # first time only
npm run dev
```

Open <http://localhost:5173>. Demo accounts are created on the first start:

| Email | Role | What to notice |
|---|---|---|
| `admin@demo.test` | Company admin | Sees all sites and can add people |
| `manager@demo.test` | Safety manager | Manages sites but cannot add people |
| `supervisor@demo.test` | Supervisor | Sees one site and has no edit buttons |

The password for all three is `terrawatch-demo`. These accounts only exist when the `local` profile is on, which `compose.yaml` does for you. On a server they do not exist.

Run the tests with `./mvnw test` in `backend` and `npm test` in `frontend`.

## 2. How signing in works

There are two tokens, because one cannot be both safe and convenient.

| | Access token | Refresh token |
|---|---|---|
| What it is | A signed JWT | A long random value |
| Lasts | 15 minutes | 14 days |
| Kept in the browser | In memory only | In an HttpOnly cookie |
| Kept on the server | Not stored | Only its hash is stored |
| Used for | Every API call | Getting a new access token |

```text
1. Login             -> access token in the response, refresh token in a cookie
2. API call          -> Authorization: Bearer <access token>
3. 15 minutes later  -> the API answers 401
4. POST /auth/refresh -> new access token, new cookie, old cookie stops working
5. The first call is repeated. The user notices nothing.
```

**Why not keep the JWT in `localStorage`?** Any script injected into the page could read it. JavaScript cannot read an HttpOnly cookie.

**Why does each refresh token work only once?** A stolen one becomes useless as soon as either side has used it.

**What is the cost of a JWT?** It cannot be cancelled early. If someone's role changes, the old one still works for up to 15 minutes. That is why it is short-lived.

## 3. Keeping companies apart

Many companies share one database. This is called multi-tenancy. The rule is that **the company ID always comes from the token, never from the request.**

- Every site query includes the company ID.
- Another company's site returns 404, not 403. A 403 would confirm that it exists.
- `SiteApiTests.companiesCannotTouchEachOthersSites` tests reading, changing and deleting.

Hiding a button in React is a convenience, not security. The server checks every request itself.

## 4. Reading order

Backend, under `backend/<service>/src/main/java/com/terrawatch/`. The service is `core`, and `common` for steps 1 and 5:

| Step | File | What to look for |
|---|---|---|
| 1 | `security/SecurityConfig` | Which paths are public, and how tokens are checked |
| 2 | `identity/AuthController` | Endpoints and the cookie settings |
| 3 | `identity/AuthService` | Register, login, refresh |
| 4 | `identity/TokenService` | Creating both tokens, using a refresh token once |
| 5 | `security/CurrentUserArgumentResolver` | How controllers receive the signed-in user |
| 6 | `sites/SiteController` | `@PreAuthorize` role rules |
| 7 | `sites/SiteService` | Company and supervisor rules |
| 8 | `sites/Site` | An ordered list stored in its own table |

Frontend, under `frontend/src/`:

| Step | File | What to look for |
|---|---|---|
| 1 | `main.tsx` | Routes and providers |
| 2 | `api/client.ts` | Adding the token and renewing it. The most important file |
| 3 | `auth/AuthProvider.tsx` | Restoring the session after a reload |
| 4 | `pages/MapPage.tsx` | Loading data with React Query |
| 5 | `pages/SiteForm.tsx` | Form state and the map picker |

## 5. Details worth knowing

- **Passwords** are hashed with bcrypt, which is slow on purpose. Refresh tokens use fast SHA-256, because they are random and cannot be guessed from a word list.
- **Login** gives the same answer for a wrong password and an unknown email. It also does the same hashing work for both, so timing does not give it away.
- **CSRF protection is off** because API calls need a header that other websites cannot send. The one cookie is `SameSite=Strict`.
- **No CORS setup** is needed. Vite passes `/api` calls to the backend, so the browser sees one address.
- **Swapping two contacts** would briefly break the "one person once" rule. The constraint is `DEFERRABLE`, so PostgreSQL checks it at commit.
- **Loading sites** fetches every contact with one query, which avoids N+1.
- **Signing out clears the React Query cache**, so the next user never sees the last user's data.

## 6. Known gaps

| Gap | Plan |
|---|---|
| Login attempts are not limited | Done in phase 5 |
| No password reset, change or email check | Can follow email in phase 3 |
| The admin chooses a person's first password | An emailed invitation would be better |
| People cannot be edited or removed yet | To be added |

The browser console shows a 401 when a visitor is not signed in. This is normal: the page asks whether a session exists, and the answer is no.

## 7. Interview questions

1. What is the difference between authentication and authorisation?
2. How does Spring Security process a request?
3. Why use a refresh token as well as an access token?
4. When is it safe to turn CSRF protection off?
5. How do you stop one customer from seeing another's data?
6. What does `@PreAuthorize` do that URL rules do not?
7. In React, what problem does React Query solve?

<details>
<summary>Short answers</summary>

1. Authentication asks who you are. Authorisation asks what you may do. They fail with 401 and 403.
2. A chain of filters runs before the controller. One reads the token, checks its signature and expiry, and stores the user in the security context. Later ones check permissions.
3. The access token is short-lived, which limits the damage if it leaks. The refresh token avoids asking for the password every 15 minutes, and the server can cancel it.
4. When the browser does not attach credentials by itself, as with a bearer token in a header.
5. Take the company from the verified token, include it in every query, and test it with two companies.
6. It protects the method itself, using roles or method arguments, whichever URL leads there.
7. It handles data that lives on the server: loading, errors, caching, refetching and sharing it between components.

</details>

## 8. Practise

1. Sign in as each demo user and compare what you see.
2. In the browser's developer tools, open the Network tab and reload. Find the `refresh` call and its cookie.
3. Copy the `accessToken` from its response and decode the middle part. What does it contain, and why is there no password?
4. In `SiteRepository`, imagine `findByIdAndCompanyId` were just `findById`. Which test would fail?
