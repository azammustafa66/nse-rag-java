"""Diagnose the database connection and schema."""

from retrieval_service import store


def main() -> None:
	"""Connect, create the schema if needed, and print database details."""
	with store.connect() as conn:
		print('connected to:', conn.execute('SELECT current_database(), current_user').fetchone())
		store.create_schema(conn)
		print('visible in session:', conn.execute("SELECT to_regclass('chunks')").fetchone())


if __name__ == '__main__':
	main()
