# Online Food Ordering System — Kubernetes Deployment & Monitoring (SET B — SSED AI316B)

## Student & Repository Details

- **Name**: Aarjav Jain
- **University Roll No**: `202401100400001`
- **Branch / Section**: CSE(AIML) - A
- **KIET Email**: `aarjav.2428cseaiml25@kiet.edu`
- **GitHub**: `aarjav100` (`aarjav100jain@gmail.com`)
- **Fork Repository**: https://github.com/aarjav100/SSED-ESE-Set-B
- **Upstream Repository**: https://github.com/atindeRR/SSED-ESE-Set-B
- **Docker Hub**: `aarjav100/food-ordering-backend:v2`, `aarjav100/food-ordering-frontend:v1`
- **Full Submission Report**: [SSED_ESE_SetB_Aarjav_Jain_202401100400001_Report.pdf](./SSED_ESE_SetB_Aarjav_Jain_202401100400001_Report.pdf)

---

## Architecture Overview

- **Namespace `food-ordering`**:
  - `frontend`: Angular 18 SPA served by `nginx:alpine` (`NodePort 30080`, proxies `/api/` and `/actuator/` to `http://backend:8080`).
  - `backend`: Java 17 Spring Boot 3.3.5 REST API (`ClusterIP :8080`, `/api/menu`, `/api/orders`, `/health`, `/actuator/prometheus`).
  - `mysql`: MySQL 8 (`ClusterIP :3306`) backed by `1Gi` `PersistentVolumeClaim` (`mysql-pvc`).
- **Namespace `monitoring`**:
  - `prometheus`: Scrapes `backend.food-ordering.svc.cluster.local:8080/actuator/prometheus` and `kube-state-metrics.monitoring.svc.cluster.local:8080` every `15s` (`NodePort 30090`).
  - `kube-state-metrics`: Exports Kubernetes deployment/pod readiness metrics (`ClusterIP :8080`).
  - `grafana`: Provisioned Prometheus datasource, **Food Ordering Application Performance** dashboard (`monitoring/dashboards/food-ordering-dashboard.json`), and **High API p95 Latency (>1s)** alert rule (`NodePort 30030`).

---

## Quick Start (PowerShell)

### 1. Build & Push Docker Images
```powershell
docker build -t aarjav100/food-ordering-backend:v2 ./backend
docker build -t aarjav100/food-ordering-frontend:v1 ./frontend
docker login
docker push aarjav100/food-ordering-backend:v2
docker push aarjav100/food-ordering-frontend:v1
```

### 2. Deploy Application & Monitoring to Kubernetes
```powershell
kubectl apply -f k8s/
kubectl apply -f monitoring/
```

### 3. Verify Cluster & Access URLs
```powershell
kubectl get pods,svc,pvc -n food-ordering
kubectl get pods,svc -n monitoring

# Port-forward URLs (or use NodePorts 30080, 30090, 30030 if exposed)
kubectl port-forward -n food-ordering svc/frontend 18081:80
kubectl port-forward -n monitoring svc/prometheus 19090:9090
kubectl port-forward -n monitoring svc/grafana 13000:3000
```
- **Frontend UI**: `http://localhost:18081` (or `http://localhost:30080`)
- **Prometheus**: `http://localhost:19090` (or `http://localhost:30090`)
- **Grafana**: `http://localhost:13000` (or `http://localhost:30030`, credentials: `admin` / `admin-change-me`)

---

## PromQL Queries & Alerting

- **Q1 — HTTP Request Rate**: `sum(rate(http_server_requests_seconds_count[5m]))`
- **Q2 — 95th Percentile Latency**: `histogram_quantile(0.95, sum by (le) (rate(http_server_requests_seconds_bucket[5m])))`
- **Q3 — HTTP 5xx Error Rate**: `sum(rate(http_server_requests_seconds_count{status=~"5.."}[5m]))`
- **Alert Rule**: `High API p95 Latency (>1s)` (`1m` evaluation interval, `2m` pending period) with minimum-traffic guard `($A > 1) && ($B > 0.05)` and `noDataState: OK` / `execErrState: OK` to avoid false alerts during idle periods.

---

## Screenshots Evidence (`screenshots/`)

All 18 verification screenshots (`01_github_fork_repo.png` through `18_alert_rule_config.png`) are stored in [`screenshots/`](./screenshots/) and embedded in [`SSED_ESE_SetB_Aarjav_Jain_202401100400001_Report.pdf`](./SSED_ESE_SetB_Aarjav_Jain_202401100400001_Report.pdf).
