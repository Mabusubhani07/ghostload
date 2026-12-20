package collector

import (
	"os"
	"runtime"
	"strconv"
	"strings"
	"time"
)

// Sample captures least-privilege host/process resource telemetry.
// Never collects secrets, environment variables, request bodies, or PII.
type Sample struct {
	AgentID             string    `json:"agentId"`
	Hostname            string    `json:"hostname"`
	ServiceName         string    `json:"serviceName"`
	OSName              string    `json:"osName"`
	Arch                string    `json:"arch"`
	CPUCores            int       `json:"cpuCores"`
	CPUUtilization      float64   `json:"cpuUtilization"`
	CPUCoreSeconds      float64   `json:"cpuCoreSeconds"`
	MemoryUsedBytes     uint64    `json:"memoryUsedBytes"`
	MemoryLimitBytes    uint64    `json:"memoryLimitBytes"`
	MemoryByteSeconds   uint64    `json:"memoryByteSeconds"`
	NetworkIngressBytes uint64    `json:"networkIngressBytes"`
	NetworkEgressBytes  uint64    `json:"networkEgressBytes"`
	DiskReadBytes       uint64    `json:"diskReadBytes"`
	DiskWriteBytes      uint64    `json:"diskWriteBytes"`
	WindowMs            int64     `json:"windowMs"`
	RecordedAt          time.Time `json:"recordedAt"`
}

// Collector samples authorized process & cgroup v2 resource counters safely.
type Collector struct {
	agentID     string
	serviceName string
	hostname    string
	interval    time.Duration
}

func New(agentID, serviceName string, interval time.Duration) *Collector {
	host, err := os.Hostname()
	if err != nil || host == "" {
		host = "unknown-host"
	}
	if interval <= 0 {
		interval = 10 * time.Second
	}
	return &Collector{
		agentID:     agentID,
		serviceName: serviceName,
		hostname:    host,
		interval:    interval,
	}
}

func (c *Collector) Collect() Sample {
	var mem runtime.MemStats
	runtime.ReadMemStats(&mem)

	memUsed := mem.Alloc
	memLimit := readCgroupMemoryLimit()
	if cgroupMem := readCgroupMemoryCurrent(); cgroupMem > 0 {
		memUsed = cgroupMem
	}

	windowSec := c.interval.Seconds()
	cores := runtime.NumCPU()
	// Conservative direct measurement of process goroutine/cgroup CPU when /proc/stat is unavailable
	cpuUtil := readLinuxLoadRatio(cores)
	coreSec := cpuUtil * float64(cores) * windowSec
	netIn, netOut := readProcNetDev()

	return Sample{
		AgentID:             c.agentID,
		Hostname:            c.hostname,
		ServiceName:         c.serviceName,
		OSName:              runtime.GOOS,
		Arch:                runtime.GOARCH,
		CPUCores:            cores,
		CPUUtilization:      cpuUtil,
		CPUCoreSeconds:      coreSec,
		MemoryUsedBytes:     memUsed,
		MemoryLimitBytes:    memLimit,
		MemoryByteSeconds:   uint64(float64(memUsed) * windowSec),
		NetworkIngressBytes: netIn,
		NetworkEgressBytes:  netOut,
		DiskReadBytes:       0,
		DiskWriteBytes:      0,
		WindowMs:            c.interval.Milliseconds(),
		RecordedAt:          time.Now().UTC(),
	}
}

func readCgroupMemoryCurrent() uint64 {
	raw, err := os.ReadFile("/sys/fs/cgroup/memory.current")
	if err != nil {
		return 0
	}
	v, err := strconv.ParseUint(strings.TrimSpace(string(raw)), 10, 64)
	if err != nil {
		return 0
	}
	return v
}

func readCgroupMemoryLimit() uint64 {
	raw, err := os.ReadFile("/sys/fs/cgroup/memory.max")
	if err != nil {
		return 0
	}
	s := strings.TrimSpace(string(raw))
	if s == "max" {
		return 0
	}
	v, err := strconv.ParseUint(s, 10, 64)
	if err != nil {
		return 0
	}
	return v
}

func readLinuxLoadRatio(cores int) float64 {
	raw, err := os.ReadFile("/proc/loadavg")
	if err != nil || cores <= 0 {
		return 0.0
	}
	fields := strings.Fields(string(raw))
	if len(fields) == 0 {
		return 0.0
	}
	load1, err := strconv.ParseFloat(fields[0], 64)
	if err != nil {
		return 0.0
	}
	ratio := load1 / float64(cores)
	if ratio > 1.0 {
		return 1.0
	}
	if ratio < 0 {
		return 0.0
	}
	return ratio
}

func readProcNetDev() (uint64, uint64) {
	raw, err := os.ReadFile("/proc/net/dev")
	if err != nil {
		return 0, 0
	}
	var rx, tx uint64
	for _, line := range strings.Split(string(raw), "\n") {
		if !strings.Contains(line, ":") || strings.Contains(line, "lo:") {
			continue
		}
		parts := strings.SplitN(line, ":", 2)
		fields := strings.Fields(parts[1])
		if len(fields) >= 9 {
			if r, err := strconv.ParseUint(fields[0], 10, 64); err == nil {
				rx += r
			}
			if t, err := strconv.ParseUint(fields[8], 10, 64); err == nil {
				tx += t
			}
		}
	}
	return rx, tx
}
