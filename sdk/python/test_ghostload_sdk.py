import unittest
from ghostload_sdk import GhostloadClient


class GhostloadPythonSdkTest(unittest.TestCase):
    def test_load_shedding_and_lifecycle_sequence(self):
        client = GhostloadClient("http://127.0.0.1:19999", "", "py-search-svc", max_queue_size=16)
        op = client.start_operation("GET /search", equivalence_key="q:laptop", data_version="v1")
        op.mark_operation_cancelled("CLIENT_DISCONNECTED")
        op.mark_result_discarded("res-1", "CLIENT_GONE")
        op.complete()
        self.assertEqual(client.pending_count(), 4)
        for i in range(20):
            client.enqueue({"eventId": f"e-{i}"})
        self.assertEqual(client.pending_count(), 16)
        self.assertEqual(client.dropped_events, 8)


if __name__ == "__main__":
    unittest.main()
