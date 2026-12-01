AEROOPS INTERACTIVE PROTOTYPE

WINDOWS
1. Extract the entire ZIP. Do not run files from inside the ZIP viewer.
2. Install Python 3 if it is not installed (python.org). No pip packages are needed.
3. Double-click Launch.bat. Your browser opens http://127.0.0.1:8080/.
4. Keep the terminal window open. Press Ctrl+C to stop the server.

MAC / LINUX
From the extracted AeroOps-Prototype folder, run:
  python3 serve.py

ALTERNATIVE
Open app/index.html directly for a quick preview. A local server is recommended
for consistent browser behaviour and browser-local storage.

WHAT IS INCLUDED
- Airport operations overview with aircraft photograph and charts.
- Searchable arrivals/departures and flight detail drawer.
- Stand cards and turnaround task examples.
- Resource allocation example.
- Terminal & task intelligence: terminal, gate, work-area and flight scopes.
- Pending/shifted tasks, staffing and equipment demand, conflict checks.
- AO101 delay simulation and task-level affected-resource details.
- CSV exports and light/dark theme.

In the sidebar choose Terminals & tasks to explore the latest planning dashboard.
Try adding 60 minutes to AO101 and filtering Flights to AO101. Open a task to see
revised times, assigned resources and overlapping commitments.

IMPORTANT LIMITS
This is a static concept prototype. Flight numbers, gates, staff, tasks and weather
are synthetic. No live API, workforce system, database or operational commands
are connected. Planning changes generally reset on reload. Some task selections
persist within the browser session, and theme preference persists locally.
No API keys, hosting credentials or sign-in are needed for this local copy.
The server listens only on your own computer (127.0.0.1).

The aircraft photograph is bundled. Google Fonts are optional online assets;
without internet, the browser uses system fonts. Application data stays local.

IMAGE CREDIT
John Taggart: Emirates A380 (A6-EUM) at London Heathrow, June 2018.
https://commons.wikimedia.org/wiki/File:Emirates_A380_(A6-EUM)_@_LHR,_June_2018.jpg
CC BY-SA 2.0: https://creativecommons.org/licenses/by-sa/2.0/
The prototype crops the displayed image. Emirates-inspired styling does not
imply endorsement. The photograph remains subject to its original licence.
