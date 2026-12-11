import os
import sys
from pathlib import Path

os.environ.setdefault("TEXTING_DATABASE_URL", "postgresql+psycopg://postgres:postgres@127.0.0.1:5432/texting_test")
os.environ.setdefault("TEXTING_SECRET_KEY", "test-only-secret-key-not-for-production")
sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "stage-texting" / "00-texting" / "files" / "app"))

import pytest
from fastapi.testclient import TestClient
import main


@pytest.fixture
def client(tmp_path, monkeypatch):
    token_file = tmp_path / "setup.token"
    token_file.write_text("test-one-time-token", encoding="utf-8")
    monkeypatch.setattr(main, "SETUP_TOKEN_FILE", token_file)
    with TestClient(main.app) as test_client:
        with main.engine.begin() as conn:
            conn.execute(main.text("DELETE FROM admin_account"))
        with main._attempts_lock:
            main._attempts.clear()
        yield test_client
