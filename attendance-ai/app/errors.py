"""One error type; the handler in main.py renders it as {"error": CODE, ...} (SRS 5.2)."""
from __future__ import annotations


class AiError(Exception):
    def __init__(self, code: str, message: str, status: int = 422, **extra):
        super().__init__(message)
        self.code = code
        self.message = message
        self.status = status
        self.extra = extra
