# Company Event Organizer

A company event planner with a Java Spring Boot REST API and a Vite JavaScript
frontend. The public page lists events, and the separate admin page can create
and remove events by UUID or advance the FIFO event queue.

## Current versions

- Backend: `0.0.1-SNAPSHOT` using Spring Boot `4.1.1` and Java `25`.
- Frontend: package version `0.0.0` using Vite `8.3.4`.

## Requirements

- JDK 25
- Node.js and npm

## Run locally

Start the backend in one terminal:

```powershell
cd backend/Java.backend
.\gradlew.bat bootRun
```

Start the frontend in a second terminal:

```powershell
cd "frontend/Event organizer"
npm install
npm run dev
```

Open the Vite URL shown in the terminal (usually `http://localhost:5173`).
The public events page is at `/`, and event management is at `/admin.html`.
The frontend calls `http://localhost:8080/api/events` by default. Set
`VITE_API_URL` in a frontend `.env` file to use a different API URL.

## Events API

- `GET /api/events` lists events.
- `GET /api/events/{id}` returns an event by UUID.
- `POST /api/events` creates an event with a required `name` and an optional
  `description`. Dates and locations are not collected. The backend assigns
  an ID and queue timestamp.
- `DELETE /api/events/{id}` removes an event.
- `DELETE /api/events/first` removes the first event and advances the queue.

Events are held in an in-memory doubly linked FIFO queue, with a UUID hashmap
for direct lookup and removal. Listings retain submission order; the queue is
cleared when the backend restarts. The legacy `Event.java` source is excluded
from compilation; event API objects use `EventRecord` instead.

## Tests

Run the automated backend JUnit tests with:

```powershell
cd backend/Java.backend
.\gradlew.bat test
```

Build the frontend with:

```powershell
cd "frontend/Event organizer"
npm run build
```
