package transport

import (
	"bytes"
	"context"
	"encoding/json"
	"fmt"
	"net/http"
	"sync"
	"time"

	"github.com/ghostload/go-agent/internal/collector"
)

// Client batches telemetry with a bounded buffer and tracks dropped samples on outage.
type Client struct {
	endpoint   string
	apiKey     string
	version    string
	httpClient *http.Client

	mu      sync.Mutex
	buffer  []collector.Sample
	maxBuf  int
	dropped uint64
}

func New(endpoint, apiKey, version string, maxBuf int) *Client {
	if maxBuf < 16 {
		maxBuf = 256
	}
	return &Client{
		endpoint:   endpoint,
		apiKey:     apiKey,
		version:    version,
		httpClient: &http.Client{Timeout: 5 * time.Second},
		buffer:     make([]collector.Sample, 0, maxBuf),
		maxBuf:     maxBuf,
	}
}

func (c *Client) Enqueue(sample collector.Sample) {
	c.mu.Lock()
	defer c.mu.Unlock()
	if len(c.buffer) >= c.maxBuf {
		// Drop oldest to stay within strict memory bounds
		c.buffer = c.buffer[1:]
		c.dropped++
	}
	c.buffer = append(c.buffer, sample)
}

func (c *Client) SendHeartbeat(ctx context.Context, sample collector.Sample) error {
	c.mu.Lock()
	dropped := c.dropped
	c.mu.Unlock()

	payload := map[string]any{
		"agentId":               sample.AgentID,
		"hostname":              sample.Hostname,
		"serviceName":           sample.ServiceName,
		"agentVersion":          c.version,
		"osName":                sample.OSName,
		"arch":                  sample.Arch,
		"cpuCores":              sample.CPUCores,
		"memoryLimitBytes":      sample.MemoryLimitBytes,
		"cpuUtilization":        sample.CPUUtilization,
		"memoryUsedBytes":       sample.MemoryUsedBytes,
		"droppedTelemetryCount": dropped,
	}
	return c.postJSON(ctx, c.endpoint+"/api/v1/telemetry/agents/heartbeat", payload)
}

func (c *Client) Flush(ctx context.Context) error {
	c.mu.Lock()
	if len(c.buffer) == 0 {
		c.mu.Unlock()
		return nil
	}
	batch := make([]collector.Sample, len(c.buffer))
	copy(batch, c.buffer)
	c.buffer = c.buffer[:0]
	c.mu.Unlock()

	if err := c.postJSON(ctx, c.endpoint+"/api/v1/telemetry/resources", map[string]any{"measurements": batch}); err != nil {
		// Re-queue bounded tail on transient failure
		c.mu.Lock()
		for _, s := range batch {
			if len(c.buffer) >= c.maxBuf {
				c.dropped++
				continue
			}
			c.buffer = append(c.buffer, s)
		}
		c.mu.Unlock()
		return err
	}
	return nil
}

func (c *Client) postJSON(ctx context.Context, url string, body any) error {
	raw, err := json.Marshal(body)
	if err != nil {
		return err
	}
	req, err := http.NewRequestWithContext(ctx, http.MethodPost, url, bytes.NewReader(raw))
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
	if resp.StatusCode >= 300 {
		return fmt.Errorf("ingestion returned HTTP %d", resp.StatusCode)
	}
	return nil
}
