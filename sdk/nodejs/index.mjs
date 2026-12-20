import crypto from "node:crypto";

/**
 * GHOSTLOAD Node.js Semantic Lifecycle SDK (v1.0)
 * Non-blocking bounded buffer with load shedding.
 */
export class GhostloadClient {
  constructor({ endpointBaseUrl, apiKey, serviceName, maxQueueSize = 2048 }) {
    this.endpointBaseUrl = endpointBaseUrl.replace(/\/$/, "");
    this.apiKey = apiKey || "";
    this.serviceName = serviceName;
    this.maxQueueSize = Math.max(16, maxQueueSize);
    this.queue = [];
    this.droppedEvents = 0;
  }

  enqueue(event) {
    if (this.queue.length >= this.maxQueueSize) {
      this.droppedEvents += 1;
      return false;
    }
    this.queue.push(event);
    return true;
  }

  startOperation(operationName, opts = {}) {
    const operationId = `op-${crypto.randomUUID()}`;
    const startWall = Date.now();
    const startCpu = process.cpuUsage();

    const emit = (eventType, extra = {}) =>
      this.enqueue({
        schemaVersion: "1.0",
        eventId: crypto.randomUUID(),
        eventType,
        eventTimestamp: new Date().toISOString(),
        serviceName: this.serviceName,
        operationId,
        operationName,
        mandatorySideEffect: Boolean(opts.mandatorySideEffect),
        equivalenceKey: opts.equivalenceKey || undefined,
        dataVersion: opts.dataVersion || undefined,
        ...extra,
      });

    emit("OPERATION_STARTED", { cpuTimeMs: 0 });

    const elapsedCpuMs = () => {
      const diff = process.cpuUsage(startCpu);
      return Math.round((diff.user + diff.system) / 1000);
    };

    return {
      operationId,
      markOperationCancelled: (reason = "CLIENT_DISCONNECTED") =>
        emit("OPERATION_CANCELLED", {
          cancellationReason: reason,
          durationMs: Date.now() - startWall,
          cpuTimeMs: elapsedCpuMs(),
        }),
      markResultConsumed: (resultId, consumerId = "client") =>
        emit("RESULT_CONSUMED", { resultId, consumerId }),
      markResultDiscarded: (resultId, reason = "CLIENT_GONE") =>
        emit("RESULT_DISCARDED", { resultId, cancellationReason: reason }),
      complete: () =>
        emit("OPERATION_COMPLETED", {
          durationMs: Date.now() - startWall,
          cpuTimeMs: elapsedCpuMs(),
        }),
    };
  }

  async flush() {
    if (!this.apiKey || this.queue.length === 0) return 0;
    const batch = this.queue.splice(0, 64);
    const dropped = this.droppedEvents;
    this.droppedEvents = 0;
    try {
      const res = await fetch(`${this.endpointBaseUrl}/api/v1/telemetry/lifecycle`, {
        method: "POST",
        headers: { "Content-Type": "application/json", "X-Ghostload-Key": this.apiKey },
        body: JSON.stringify({
          schemaVersion: "1.0",
          sdkName: "ghostload-sdk-nodejs",
          sdkVersion: "0.6.0",
          droppedEventsSinceLastBatch: dropped,
          events: batch,
        }),
      });
      return res.ok ? batch.length : 0;
    } catch {
      return 0;
    }
  }
}
