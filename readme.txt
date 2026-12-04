================================================================================
SMART GEO-TAGGED LANDMARKS - CSE 489 LAB EXAM
Course: CSE 489 - Mobile Application Development
================================================================================

1. PROJECT OVERVIEW
--------------------------------------------------------------------------------
Smart Geo-Tagged Landmarks is a native Android mobile application developed in
Kotlin for the CSE 489 Lab Exam. The application interacts with the faculty-
provided REST API to visualize, create, visit, soft-delete, and restore geo-
tagged landmarks across Bangladesh. Built with an offline-first architecture,
it caches landmark data and visit histories in a local SQLite database and uses
Android WorkManager to reliably synchronize queued offline visits and poll
asynchronous server-side distance calculations in the background.


2. FEATURES IMPLEMENTED
--------------------------------------------------------------------------------
- Four-Tab Bottom Navigation Interface:
  1. Map Tab: Renders an interactive OpenStreetMap (osmdroid) centered on
     Bangladesh (23.6850, 90.3563). Displays all active landmarks using custom
     dynamic score-colored markers (Red for low scores, Orange for mid scores,
     Green for high scores). Tapping any marker reveals a detail card with
     coordinates, score, visit count, average distance, and a direct visit button.
  2. Landmarks Tab: Displays all active landmarks in a RecyclerView list with
     images (loaded via Coil), coordinates, activity-based scores, visit
     counts, and average distances. Includes real-time score sorting (Default,
     High to Low, Low to High), minimum-score filtering, and soft-delete with
     an immediate Snackbar Undo option.
  3. Activity Tab: Displays chronological visit history including landmark ID
     and title, formatted timestamp, sync status (Queued Offline, Polling, or
     Completed), and the server-computed distance in meters. Includes a manual
     "Sync Queue" trigger alongside automatic background syncing.
  4. Add/View Tab: Allows creating new geo-tagged landmarks with automatic GPS
     coordinate fetching and optional image selection (auto-scaled and
     compressed to JPEG under 2MB). Also maintains a local "Deleted Landmarks
     History" list with one-tap restoration and manual ID restoration.

- Asynchronous Visit Processing & Background Job Queue:
  Captures the user's current GPS coordinates via FusedLocationProviderClient,
  submits an asynchronous visit request, and delegates background polling to
  WorkManager without blocking the main UI thread.

- User Feedback & Error Handling:
  Provides non-intrusive Snackbar notifications for confirmations and Undo
  actions, and displays detailed AlertDialogs for network or HTTP errors.


3. API USAGE
--------------------------------------------------------------------------------
Base URL: "given by my faculty"
Authentication: An OkHttp interceptor automatically appends the query parameter
`key=mystudentid` to every outgoing HTTP request.

Endpoints Integrated:
- GET  ?action=get_landmarks&key=22201170
  Fetches the active list of landmarks (id, title, lat, lon, image, score,
  visit_count, avg_distance) and updates the local SQLite cache.
- POST ?action=visit_landmark&key=22201170
  Sends a JSON payload (`landmark_id`, `user_lat`, `user_lon`) and receives an
  asynchronous `job_id` with status `"pending"`.
- GET  ?action=get_job_status&key=22201170&job_id={id}
  Polled periodically by WorkManager until the job transitions from `"pending"`
  to `"done"` (returning the computed `distance`) or `"failed"`.
- POST ?action=create_landmark&key=22201170
  Creates a new landmark using `@FormUrlEncoded` fields (`title`, `lat`, `lon`)
  for text-only entries or OkHttp `MultipartBody` (`form-data`) when attaching
  a compressed JPEG `image` file.
- POST ?action=delete_landmark&key=22201170
  Soft-deletes a landmark by `id` (`@FormUrlEncoded`) and records it in the
  local deleted-landmarks history table.
- POST ?action=restore_landmark&key=22201170
  Restores a soft-deleted landmark by `id` (`@FormUrlEncoded`) and refreshes
  the active landmark cache.


4. OFFLINE STRATEGY
--------------------------------------------------------------------------------
The application follows a local-first, single-source-of-truth offline strategy
backed by SQLite (`LocalDatabaseHelper.kt`):
- Local Caching: Three SQLite tables (`landmarks`, `visits`, and
  `deleted_landmarks`) persist all fetched landmarks, visit logs, job states,
  and soft-deleted landmark metadata across app restarts and airplane mode.
- Seamless Offline Viewing: On launch or network loss, the UI immediately
  observes Kotlin `StateFlow` streams backed by SQLite so the map, landmark
  list, sorting/filtering, and visit history remain fully functional offline.
- Offline Visit Queueing: Tapping "Visit Now" while offline writes a record
  with status `"OFFLINE_QUEUED"` directly into the local `visits` table and
  schedules a unique `WorkManager` task (`VisitPollWorker`) constrained with
  `NetworkType.CONNECTED` and exponential backoff.
- Automatic Queue Draining: When internet connectivity is restored, WorkManager
  wakes up automatically, submits all `"OFFLINE_QUEUED"` visits to obtain their
  `job_id`s, polls `get_job_status` until resolved, updates SQLite with the
  final distances, and refreshes the cached landmark scores.


5. ARCHITECTURE USED
--------------------------------------------------------------------------------
The project uses a clean Repository + Single-Source-of-Truth architecture
organized into four packages under `com.cse489.smartlandmarks`:
- `network/`: `RetrofitClient` (OkHttp client with query-key interceptor,
  timeouts, and logging), `LandmarkApiService` (Retrofit endpoint definitions),
  `Models.kt` (Gson data models), and `MultipartHelper` (bitmap downscaling,
  JPEG compression, and RFC 7578 `MultipartBody` construction).
- `data/`: `LocalDatabaseHelper` (SQLite database v2 exposing reactive
  `StateFlow` streams for landmarks, visits, and deleted history) and
  `LandmarkRepository` (coordinates API synchronization, cache updates, and
  WorkManager scheduling).
- `worker/`: `VisitPollWorker` (`CoroutineWorker` responsible for draining
  offline visit queues, polling `get_job_status`, and updating SQLite).
- `ui/`: `MainActivity` (hosts BottomNavigationView, handles runtime location
  permissions and FusedLocationProviderClient) alongside `MapFragment`,
  `LandmarksFragment`, `ActivityFragment`, `AddManageFragment`, `LandmarkAdapter`,
  and `VisitAdapter` using Android ViewBinding.


6. CHALLENGES FACED
--------------------------------------------------------------------------------
1. Asynchronous Visit Polling & Process Survival:
   Because `visit_landmark` returns a pending `job_id` rather than immediate
   distance metrics, blocking the UI thread or using fragile coroutines tied to
   Fragment lifecycles risked losing updates if the user switched tabs or
   closed the app. Using a unique `WorkManager` `CoroutineWorker` with network
   constraints solved both background polling and offline queue draining.
2. Multipart Image Upload & Server Firewall Compatibility:
   Large camera photos (HEIC/PNG/high-resolution JPEGs) exceeded upload limits
   and triggered Nginx `403 Forbidden` responses when sent with extra per-part
   headers. Downscaling bitmaps, compressing to standard JPEG format, and
   constructing clean `MultipartBody.Builder` form-data parts resolved image
   uploads reliably.
3. Map Integration & Dynamic Score Visualization:
   Implementing OpenStreetMap (`osmdroid`) centered on Bangladesh with custom
   canvas-drawn pin bitmaps colored dynamically relative to the min/max score
   range ensured clear visual differentiation across changing server scores.
4. Soft-Delete Usability:
   Since soft-deleted landmarks disappear from `get_landmarks`, remembering
   numeric IDs to restore them was inconvenient. Adding a `deleted_landmarks`
   table in SQLite enabled a visual deleted-history list on the Add/View tab
   for one-tap restoration.