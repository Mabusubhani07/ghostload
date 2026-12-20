package ghostload

import (
	"bytes"
	"context"
	"encoding/json"
	"net/http"
	"sync"
	"time"
)

type LifecycleEvent struct {
	SchemaVersion       string `json:"schemaVersion"`
	EventID             string `json:"eventId"`
	EventType           string `json:"eventType"`
	EventTimestamp      string `json:"eventTimestamp"`
	ServiceName         string `json:"serviceName"`
	OperationID         string `json:"operationId"`
	OperationName       string `json:"operationName,omitempty"`
	CancellationReason  string `json:"cancellationReason,omitempty"`
	MandatorySideEffect bool   `json:"mandatorySideEffect,omitempty"`
	DurationMs          int64  `json:"durationMs,omitempty"`
}

type Client struct {
	endpoint    string
	apiKey      string
	serviceName string
	httpClient  *http.Client
	mu          sync.Mutex
	queue       []LifecycleEvent
	maxQueue    int
	dropped     int64
}

func NewClient(endpoint, apiKey, serviceName string) *Client {
	return &Client{
		endpoint:    endpoint,
		apiKey:      apiKey,
		serviceName: serviceName,
		httpClient:  &http.Client{Timeout: 3 * time.Second},
		maxQueue:    2048,
	}
}

func (c *Client) Enqueue(ev LifecycleEvent) bool {
	c.mu.Lock()
	defer c.mu.Unlock()
	if len(c.queue) >= c.maxQueue {
		c.dropped++
		return false
	}
	c.queue = append(c.queue, ev)
	return true
}

func (c *Client) Flush(ctx context.Context) error {
	c.mu.Lock()
	if len(c.queue) == 0 || c.apiKey == "" {
		c.mu.Unlock()
		return nil
	}
	batch := make([]LifecycleEvent, len(c.queue))
	copy(batch, c.queue)
	c.queue = c.queue[:0]
	dropped := c.dropped
	c.dropped = 0
	c.mu.Unlock()

	raw, err := json.Marshal(map[string]any{
		"schemaVersion":               "1.0",
		"sdkName":                     "ghostload-sdk-go",
		"sdkVersion":                  "0.6.0",
		"droppedEventsSinceLastBatch": dropped,
		"events":                      batch,
	})
	if err != nil {
		return err
	}
	req, err := http.NewRequestWithContext(ctx, http.MethodPost, c.endpoint+"/api/v1/telemetry/lifecycle", bytes.NewReader(raw))
	if err != nil {
		return err
	}
	req.Header.Set("Content-Type", "application/json")
	req.Header.Set("X-Ghostload-Key", c.apiKey)
	resp, err := c.httpClient.Do(req)
	if err != nil {
		return err
	}
	defer resp.Body.Close()
	return nil
}
