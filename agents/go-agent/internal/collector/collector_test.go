package collector

import (
	"testing"
	"time"
)

func TestCollectProducesValidSample(t *testing.T) {
	c := New("agent-test-1", "checkout-service", 5*time.Second)
	s := c.Collect()
	if s.AgentID != "agent-test-1" {
		t.Fatalf("expected agent-test-1, got %s", s.AgentID)
	}
	if s.CPUCores <= 0 {
		t.Fatalf("expected positive CPUCores, got %d", s.CPUCores)
	}
	if s.WindowMs != 5000 {
		t.Fatalf("expected 5000ms window, got %d", s.WindowMs)
	}
}
