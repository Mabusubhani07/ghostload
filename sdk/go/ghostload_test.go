package ghostload

import (
	"testing"
	"time"
)

func TestClientEnqueueAndLoadShedding(t *testing.T) {
	c := NewClient("http://127.0.0.1:19999", "", "go-order-svc")
	c.maxQueue = 16
	for i := 0; i < 25; i++ {
		c.Enqueue(LifecycleEvent{
			SchemaVersion:  "1.0",
			EventID:        "evt",
			EventType:      "OPERATION_STARTED",
			EventTimestamp: time.Now().UTC().Format(time.RFC3339),
			ServiceName:    "go-order-svc",
			OperationID:    "op-1",
		})
	}
	if len(c.queue) != 16 {
		t.Fatalf("expected bounded queue size 16, got %d", len(c.queue))
	}
	if c.dropped != 9 {
		t.Fatalf("expected 9 dropped events, got %d", c.dropped)
	}
}
