# Local & Kubernetes Deployment Guide

## 1. Local Zero-Docker Profile (Java 21 + Node 20+/24+)
```powershell
# Windows PowerShell
.\scripts\ghostload.ps1 setup
.\scripts\ghostload.ps1 build
.\scripts\ghostload.ps1 test
.\scripts\ghostload.ps1 dev
```

## 2. Distributed Infrastructure Profile (Docker Compose)
```bash
cp .env.example .env
# Edit .env with strong non-default passwords and JWT/pepper secrets
docker compose up -d
# Start control plane with distributed profile
SPRING_PROFILES_ACTIVE=distributed java -jar services/control-plane/target/ghostload-control-plane-0.2.0.jar
```

## 3. Kubernetes / Helm Deployment
1. Create namespace `ghostload` and secret `ghostload-secrets` (`jwt-secret`, `key-pepper`, `postgres-password`).
2. Apply `infrastructure/kubernetes/control-plane-deployment.yaml` or deploy the Helm chart in `infrastructure/helm/ghostload/`.
3. Verify `/actuator/health/readiness` and `/api/v1/health` return `200 UP`.
