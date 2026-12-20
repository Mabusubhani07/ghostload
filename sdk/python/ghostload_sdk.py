"""GHOSTLOAD Python Semantic Lifecycle SDK (v1.0)."""

from __future__ import annotations

import json
import queue
import threading
import time
import urllib.request
import uuid
from datetime import datetime, timezone
from typing import Dict, Optional


class GhostloadClient:
    def __init__(self, endpoint_base_url: str, api_key: str, service_name: str, max_queue_size: int = 2048):
        self.endpoint_base_url = endpoint_base_url.rstrip("/")
        self.api_key = api_key
        self.service_name = service_name
        self._queue: queue.Queue = queue.Queue(maxsize=max(16, max_queue_size))
        self.dropped_events = 0
        self._lock = threading.Lock()

    def start_operation(self, operation_name: str, mandatory_side_effect: bool = False,
                        equivalence_key: Optional[str] = None, data_version: Optional[str] = None) -> "OperationHandle":
        handle = OperationHandle(self, operation_name, mandatory_side_effect, equivalence_key, data_version)
        handle.emit("OPERATION_STARTED", cpu_time_ms=0)
        return handle

    def enqueue(self, event: Dict) -> bool:
        try:
            self._queue.put_nowait(event)
            return True
        except queue.Full:
            self.dropped_events += 1
            return False

    def pending_count(self) -> int:
        return self._queue.qsize()

    def flush(self) -> int:
        if not self.api_key:
            return 0
        with self._lock:
            events = []
            while len(events) < 64:
                try:
                    events.append(self._queue.get_nowait())
                except queue.Empty:
                    break
            if not events:
                return 0
            payload = json.dumps({
                "schemaVersion": "1.0",
                "sdkName": "ghostload-sdk-python",
                "sdkVersion": "0.6.0",
                "droppedEventsSinceLastBatch": self.dropped_events,
                "events": events,
            }).encode("utf-8")
            self.dropped_events = 0
            req = urllib.request.Request(
                f"{self.endpoint_base_url}/api/v1/telemetry/lifecycle",
                data=payload,
                headers={"Content-Type": "application/json", "X-Ghostload-Key": self.api_key},
                method="POST",
            )
            try:
                with urllib.request.urlopen(req, timeout=3):
                    return len(events)
            except Exception:
                return 0


class OperationHandle:
    def __init__(self, client: GhostloadClient, operation_name: str, mandatory_side_effect: bool,
                 equivalence_key: Optional[str], data_version: Optional[str]):
        self.client = client
        self.operation_id = f"op-{uuid.uuid4()}"
        self.operation_name = operation_name
        self.mandatory_side_effect = mandatory_side_effect
        self.equivalence_key = equivalence_key
        self.data_version = data_version
        self._start_wall = time.monotonic()
        self._start_cpu = time.process_time()

    def emit(self, event_type: str, **fields) -> None:
        ev = {
            "schemaVersion": "1.0",
            "eventId": str(uuid.uuid4()),
            "eventType": event_type,
            "eventTimestamp": datetime.now(timezone.utc).isoformat().replace("+00:00", "Z"),
            "serviceName": self.client.service_name,
            "operationId": self.operation_id,
            "operationName": self.operation_name,
            "mandatorySideEffect": self.mandatory_side_effect,
            "equivalenceKey": self.equivalence_key,
            "dataVersion": self.data_version,
        }
        ev.update({k: v for k, v in fields.items() if v is not None})
        self.client.enqueue(ev)

    def mark_operation_cancelled(self, reason: str = "CLIENT_DISCONNECTED") -> None:
        self.emit("OPERATION_CANCELLED", cancellationReason=reason,
                  durationMs=int((time.monotonic() - self._start_wall) * 1000),
                  cpuTimeMs=int((time.process_time() - self._start_cpu) * 1000))

    def mark_result_consumed(self, result_id: str, consumer_id: str = "client") -> None:
        self.emit("RESULT_CONSUMED", resultId=result_id, consumerId=consumer_id)

    def mark_result_discarded(self, result_id: str, reason: str = "CLIENT_GONE") -> None:
        self.emit("RESULT_DISCARDED", resultId=result_id, cancellationReason=reason)

    def complete(self) -> None:
        self.emit("OPERATION_COMPLETED",
                  durationMs=int((time.monotonic() - self._start_wall) * 1000),
                  cpuTimeMs=int((time.process_time() - self._start_cpu) * 1000))
