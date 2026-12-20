import test from "node:test";
import assert from "node:assert/strict";
import { GhostloadClient } from "./index.mjs";

test("Node.js SDK tracks lifecycle events and sheds load on bounded overflow", () => {
  const client = new GhostloadClient({
    endpointBaseUrl: "http://127.0.0.1:19999",
    apiKey: "",
    serviceName: "node-gateway",
    maxQueueSize: 16,
  });
  const op = client.startOperation("GET /api/cart");
  op.markOperationCancelled("CLIENT_DISCONNECTED");
  op.markResultDiscarded("res-cart", "CLIENT_GONE");
  op.complete();
  assert.equal(client.queue.length, 4);
  for (let i = 0; i < 20; i++) client.enqueue({ eventId: `e-${i}` });
  assert.equal(client.queue.length, 16);
  assert.equal(client.droppedEvents, 8);
});
