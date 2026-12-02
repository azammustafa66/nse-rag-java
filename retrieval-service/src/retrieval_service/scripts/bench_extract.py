import time
from concurrent.futures import ProcessPoolExecutor, ThreadPoolExecutor

import pdfplumber

PDF = (
	'../fetch-service/data/raw/4fc4a071157f446bfc96f71763159122059c9881870e245cb9383069906bf3e8.pdf'
)
WORKERS = 8


def extract_range(path: str, start: int, end: int) -> list[str]:
	# Each worker opens the file ITSELF: open PDF objects can't be passed between processes.
	with pdfplumber.open(path) as file:
		return [file.pages[i].extract_text() or '' for i in range(start, end)]


def split(total: int, parts: int) -> list[tuple[int, int]]:
	# 384 pages, 8 parts → (0,48), (48,96), ... so each worker gets an equal share
	size = -(-total // parts)  # ceiling division: round UP, so nothing is left over
	return [(i, min(i + size, total)) for i in range(0, total, size)]


def run(executor_cls, total: int) -> float:
	start = time.perf_counter()
	with executor_cls(max_workers=WORKERS) as ex:
		futures = [ex.submit(extract_range, PDF, a, b) for a, b in split(total, WORKERS)]
		pages = [text for f in futures for text in f.result()]  # results, in page order
	assert len(pages) == total
	return time.perf_counter() - start


# REQUIRED for processes on macOS: worker processes re-import this file, and without
# this guard each one would try to start its own workers, and so on forever.
# (The same __name__ trick you just learned, now doing real work.)
if __name__ == '__main__':
	with pdfplumber.open(PDF) as pdf:
		total = len(pdf.pages)

	t0 = time.perf_counter()
	extract_range(PDF, 0, total)
	print(f'1 thread    : {time.perf_counter() - t0:.2f} s')
	print(f'{WORKERS} threads   : {run(ThreadPoolExecutor, total):.2f} s')
	print(f'{WORKERS} processes : {run(ProcessPoolExecutor, total):.2f} s')
