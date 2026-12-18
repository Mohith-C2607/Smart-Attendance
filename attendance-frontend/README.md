# attendance-frontend

React 18 + Vite single-page app for the AR Smart Attendance System. Talks to `attendance-backend` (REST + STOMP).
Theme: `#0B0F0D` `#1F2A1F` `#3E5A3F` `#8CA98C` `#D9C7A3` `#808057`, defined once as CSS variables in `src/styles.css`.

## Run

    npm install
    copy .env.example .env      # Windows (use cp on Mac/Linux); set VITE_API_URL if the backend is not on :8080
    npm run dev                 # http://localhost:5173
    npm test                    # 46 tests against a mocked API
    npm run build               # static files in dist/

The backend must allow the origin you open the app from (`ALLOWED_ORIGIN`, default `http://localhost:5173`).
The camera works on `localhost` or over https only.

## Screens
| Route | Who | What |
| --- | --- | --- |
| `/login`, `/register` | public | Teachers register and wait for Admin approval |
| `/` | all (teachers: one-click **Take attendance** per class) | Admin: stats, **Teachers block** (assign classes, approve), **Classes block** (assign teacher, add students), quick actions. Teacher: own classes and sessions |
| `/students/enroll` | Admin | **Enroll Student**: name, roll number, class and face photos in one form |
| `/classes`, `/classes/:id` | Teacher: assigned only | Roster, sessions, start a session; Admin: create, edit, archive, assign teachers, add students |
| `/students` | Teacher read, Admin write | Search, create, CSV import, face enrollment (3-5 photos plus consent), delete face |
| `/sessions/:id` | session owner | **Take photo** tab (camera, one photo or continuous live scanning) and **Upload photo** tab (one or many photos). Green box = recognised and marked present, gold = review, red = face not recognised. Review list (confirm, reject, or pick the student), live counter, manual change with reason, audit log, finalize |
| Dashboard (teacher) | Teacher | **Attendance sheets (Excel)**: saved sheets with Download / Update / Export; scan page has an **Export Excel** button |
| `/classes/:id/report` | class access | Date range, minimum %, CSV and PDF export |
| `/users` | Admin | Approve, create, disable, reset password |

## Notes
- The login token is kept in `sessionStorage`, so it disappears when the tab closes. A 401 anywhere logs the user out.
- Photos are sent straight to the backend and are never stored by the app.
- Live mode runs two loops: a detect-only call once a second (boxes) and a continuous recognition scan (names and colours). Boxes take the identity of the face they overlap.
- Auto light: the page measures face brightness and adjusts the camera's exposure where the browser exposes it (`src/lightControl.js`).
