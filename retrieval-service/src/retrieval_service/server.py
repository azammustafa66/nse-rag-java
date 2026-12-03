"""HTTP entry point for the retrieval service."""

from fastapi import FastAPI

app = FastAPI(
	title='Retrieval Service', description='A service for retrieving data', version='1.0.0'
)


@app.get('/health', summary='Health Check', description='Check the health of the retrieval service')
def health_check() -> dict[str, str]:
	"""
	Health check endpoint to verify that the retrieval service is running.

	Returns:
	    dict: A dictionary containing the status of the service.
	"""
	return {'status': 'healthy'}
