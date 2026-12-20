FROM golang:1.23.4-alpine AS builder
WORKDIR /src
COPY go.mod ./
COPY cmd ./cmd
COPY internal ./internal
RUN CGO_ENABLED=0 GOOS=linux go build -o /out/ghostload-agent ./cmd/ghostload-agent

FROM gcr.io/distroless/static-debian12:nonroot
USER nonroot:nonroot
COPY --from=builder /out/ghostload-agent /usr/local/bin/ghostload-agent
ENTRYPOINT ["/usr/local/bin/ghostload-agent"]
