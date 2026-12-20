package main

import (
	"context"
	"log"
	"os"
	"os/signal"
	"syscall"
	"time"

	"github.com/ghostload/go-agent/internal/collector"
	"github.com/ghostload/go-agent/internal/transport"
)

const agentVersion = "0.4.0"

func envOr(key, fallback string) string {
	if v := os.Getenv(key); v != "" {
		return v
	}
	return fallback
}

func main() {
	endpoint := envOr("GHOSTLOAD_ENDPOINT", "http://localhost:8080")
	apiKey := os.Getenv("GHOSTLOAD_INGESTION_KEY")
	serviceName := envOr("GHOSTLOAD_SERVICE_NAME", "host-node")
	agentID := envOr("GHOSTLOAD_AGENT_ID", "go-agent-local")

	if apiKey == "" {
		log.Fatal("GHOSTLOAD_INGESTION_KEY is required")
	}

	col := collector.New(agentID, serviceName, 10*time.Second)
	client := transport.New(endpoint, apiKey, agentVersion, 256)

	ctx, stop := signal.NotifyContext(context.Background(), syscall.SIGINT, syscall.SIGTERM)
	defer stop()

	ticker := time.NewTicker(10 * time.Second)
	defer ticker.Stop()

	log.Printf("ghostload-agent %s started (agentId=%s, service=%s, endpoint=%s)", agentVersion, agentID, serviceName, endpoint)

	runOnce := func() {
		sample := col.Collect()
		client.Enqueue(sample)
		if err := client.SendHeartbeat(ctx, sample); err != nil {
			log.Printf("heartbeat failed: %v", err)
		}
		if err := client.Flush(ctx); err != nil {
			log.Printf("resource flush buffered after error: %v", err)
		}
	}

	runOnce()
	for {
		select {
		case <-ctx.Done():
			log.Println("ghostload-agent shutting down gracefully...")
			_ = client.Flush(context.Background())
			return
		case <-ticker.C:
			runOnce()
		}
	}
}
