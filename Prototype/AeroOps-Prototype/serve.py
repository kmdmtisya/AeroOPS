"""Serve the AeroOps demo locally using only Python's standard library."""
from functools import partial
from http.server import SimpleHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
import threading
import webbrowser

root = Path(__file__).resolve().parent / 'app'
url = 'http://127.0.0.1:8080/'
try:
    server = ThreadingHTTPServer(('127.0.0.1', 8080), partial(SimpleHTTPRequestHandler, directory=str(root)))
except OSError as exc:
    print(f'Could not start AeroOps on port 8080: {exc}')
    print('Stop another local server using that port and try again.')
    raise SystemExit(1)
print(f'AeroOps is running at {url}\nKeep this window open. Press Ctrl+C to stop.\nAll operational data is synthetic demo data.')
threading.Timer(0.8, lambda: webbrowser.open(url)).start()
try:
    server.serve_forever()
except KeyboardInterrupt:
    print('\nAeroOps stopped.')
finally:
    server.server_close()
