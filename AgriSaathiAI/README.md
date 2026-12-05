# AgriSaathi AI

Smart agriculture decision-support web application built with a React frontend and a pure Java REST API backend.

## Included Modules

- Login and Registration
- Dashboard
- Farm Profile
- Crop Explorer
- Disease Guide
- Plant Doctor
- FarmSena AI
- My Workspace
- Weather

## 1. Run Java Backend (JDK 11+)

```bash
cd backend
mkdir -p out
javac -d out src/UserRepository.java src/FarmService.java src/AgriSaathiServer.java
java -cp out AgriSaathiServer
```

Backend runs on `http://127.0.0.1:8000`.
Optional: copy `backend/.env.example` to `backend/.env` and add `GROQ_API_KEY` for live Groq AI responses.

## 2. Run Your React Frontend

Open a second terminal:

```bash
cd frontend
npm install
npm run dev
```

Open the local Vite URL (`http://localhost:5173`) in your browser. In local development, Vite proxies `/api` requests to the Java backend on port `8000`.

If the frontend and backend are hosted on different domains, create `frontend/.env` with:

```env
VITE_API_BASE_URL=https://your-java-backend-domain
```

Do not add a trailing slash. Restart Vite after changing this value. Keep API keys only in the backend environment, never in frontend variables.
