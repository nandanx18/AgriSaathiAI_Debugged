# Debug and validation report

## Fix applied
- Updated the soil-image analysis request in `frontend/src/App.jsx` to use `VITE_API_BASE_URL`, like the other API calls. This fixes requests being sent to the frontend host when the frontend and Java API are deployed on separate domains.

## Checks completed
- Java backend sources compile successfully with JDK 21 (`javac -Xlint:all`).
- Backend smoke test: `GET /api/health` returned HTTP 200 with status `ok`.
- Backend smoke test: account registration returned a user and session token.
- Backend smoke test: `/api/chat` returned a local-engine answer.
- `package.json` and `package-lock.json` are valid JSON and their root dependency declarations match.
- Standalone JavaScript files and Vite config passed `node --check`.

## Check not completed
- A full Vite production build could not be completed in this environment because npm dependency installation timed out; the Vite executable was therefore unavailable. Run `npm ci` and `npm run build` locally after extracting the ZIP to complete the frontend build check.

## Local run
1. Start the backend using the commands in `README.md`.
2. In a second terminal, run `cd frontend`, `npm ci`, then `npm run dev`.
3. Open the Vite URL shown in the terminal.
