# Online Food Ordering System — Docker & Kubernetes Deployment Guide

## 1. Architecture Summary

The application consists of three tiers deployed in the `food-ordering` Kubernetes Namespace:

1. **Frontend (`frontend`)**: Angular 18 SPA served by `nginx:alpine` on port `80` (exposed via `NodePort` `30080` and optional `Ingress`). Nginx handles Angular client-side routing (`try_files`) and reverse-proxies `/api/` and `/actuator/` requests to `http://backend:8080`, so the browser only ever talks to the frontend origin.
2. **Backend (`backend`)**: Java 17 Spring Boot 3.3.5 REST API (`food-api-1.0.0.jar`) running as a non-root user on port `8080`, exposed internally via `ClusterIP` Service `backend:8080`. Exposes `/api/menu`, `/api/orders`, `/health`, and `/actuator/prometheus`.
3. **Database (`mysql`)**: MySQL 8 (`mysql:8`) exposed internally via `ClusterIP` Service `mysql:3306` with persistent storage backed by a `1Gi` `PersistentVolumeClaim` (`mysql-pvc`).

---

## 2. Build, Tag, and Push Docker Images (PowerShell)

Run these commands from the `aarjav_SSED-ESE-Set-B` directory:

```powershell
# Build backend and frontend images
docker build -t aarjav100/food-ordering-backend:v1 ./backend
docker build -t aarjav100/food-ordering-frontend:v1 ./frontend

# Log in to Docker Hub (interactive)
docker login

# Push both images to Docker Hub
docker push aarjav100/food-ordering-backend:v1
docker push aarjav100/food-ordering-frontend:v1
```

---

## 3. Deploy to Kubernetes (PowerShell)

Ensure your local Kubernetes cluster (e.g., Docker Desktop Kubernetes) is enabled and `kubectl get nodes` succeeds.

Apply the manifests in order:

```powershell
kubectl apply -f k8s/00-namespace.yaml
kubectl apply -f k8s/01-configmap.yaml
kubectl apply -f k8s/02-secret.yaml
kubectl apply -f k8s/03-mysql-pvc.yaml
kubectl apply -f k8s/04-mysql.yaml
kubectl apply -f k8s/05-backend.yaml
kubectl apply -f k8s/06-frontend.yaml
# Optional (requires an Ingress controller such as ingress-nginx):
# kubectl apply -f k8s/07-ingress.yaml
```

Or apply the entire folder at once (files are numbered in dependency order):

```powershell
kubectl apply -f k8s/
```

---

## 4. Verification Commands

```powershell
# Check Pods, Services, PVC, ConfigMap, and Secret
kubectl get pods -n food-ordering
kubectl get svc -n food-ordering
kubectl get pvc -n food-ordering
kubectl get all,configmap,secret -n food-ordering
```

### End-to-End API & Health Testing

Access the frontend via NodePort (`http://localhost:30080`) or `kubectl port-forward`:

```powershell
# Option A: Using NodePort directly (Docker Desktop)
$baseUrl = "http://localhost:30080"

# Option B: Using port-forward in another terminal:
# kubectl port-forward -n food-ordering svc/frontend 8081:80
# $baseUrl = "http://localhost:8081"

# 1. Verify /api/menu
Invoke-RestMethod -Uri "$baseUrl/api/menu" -Method Get | ConvertTo-Json

# 2. Verify POST /api/orders
$body = @{
    items = @(
        @{ id = 1; name = "Margherita Pizza"; price = 249 }
    )
} | ConvertTo-Json -Depth 3
Invoke-RestMethod -Uri "$baseUrl/api/orders" -Method Post -ContentType "application/json" -Body $body | ConvertTo-Json

# 3. Verify backend /health (via port-forward to backend)
kubectl port-forward -n food-ordering svc/backend 8080:8080
# In another terminal:
Invoke-RestMethod -Uri "http://localhost:8080/health" -Method Get
Invoke-RestMethod -Uri "http://localhost:8080/actuator/health" -Method Get
```

---

## 5. Troubleshooting Notes

- **Pod stuck in `ImagePullBackOff` / `ErrImagePull`**: Verify the images exist locally (`docker images | Select-String food-ordering`) or were pushed to Docker Hub, and ensure `imagePullPolicy: IfNotPresent` is set in `k8s/05-backend.yaml` and `k8s/06-frontend.yaml`.
- **Backend `Init:0/1` or `CrashLoopBackOff`**: Check `kubectl logs -n food-ordering deploy/mysql` and `kubectl logs -n food-ordering deploy/backend`. Confirm `mysql` Pod is `Running` and `Ready` before `backend` starts.
- **PVC stuck in `Pending`**: Check `kubectl describe pvc mysql-pvc -n food-ordering` and `kubectl get storageclass` to ensure a default StorageClass is available.
- **502 Bad Gateway on `/api/` from frontend**: Check that the `backend` Service is running on port `8080` (`kubectl get endpoints -n food-ordering backend`).

---

## 6. Monitoring, Grafana Dashboard, and Alerting (`monitoring/`)

### Deploy the Monitoring Stack

```powershell
kubectl apply -f monitoring/00-namespace.yaml
kubectl apply -f monitoring/01-prometheus-config.yaml
kubectl apply -f monitoring/02-prometheus.yaml
kubectl apply -f monitoring/03-kube-state-metrics.yaml
kubectl apply -f monitoring/04-grafana-datasource.yaml
kubectl apply -f monitoring/06-grafana-dashboard.yaml
kubectl apply -f monitoring/07-grafana-alerting.yaml
kubectl apply -f monitoring/05-grafana.yaml
```

### Access Prometheus & Grafana

- **Prometheus**: `http://localhost:30090` (or `kubectl port-forward -n monitoring svc/prometheus 9090:9090`)
- **Grafana**: `http://localhost:30030` (or `kubectl port-forward -n monitoring svc/grafana 3000:3000`) — default credentials in `grafana-admin-secret`: `admin` / `admin-change-me`
- **Provisioned Dashboard**: **Food Ordering Application Performance** (`monitoring/dashboards/food-ordering-dashboard.json`)

### Alert Rule: `High API p95 Latency (>1s)` & Minimum-Traffic Guard

- **Evaluation interval**: `1m`, **Pending period (`for`)**: `2m`
- **Condition**: `($A > 1) && ($B > 0.05)` where:
  - `$A` = `histogram_quantile(0.95, sum by (le) (rate(http_server_requests_seconds_bucket[5m])))`
  - `$B` = `sum(rate(http_server_requests_seconds_count[5m]))`
- **Why the minimum-traffic guard (`$B > 0.05`) and `noDataState: OK` / `execErrState: OK`?**
  When there is no traffic (or very sparse traffic), `rate(http_server_requests_seconds_bucket[5m])` can be `0` across all buckets, causing `histogram_quantile(...)` to return `NaN` (No Data) or be skewed by a single stray request. Requiring `$B > 0.05` req/s and setting `No data` / `Error` states to `OK` prevents false-positive latency alerts during idle periods.
- **Test-only endpoints (`ENABLE_TEST_ENDPOINTS=true`)**:
  - `GET /api/test/slow?delayMs=1500` — sleeps and returns `200` (used to demonstrate `Normal -> Pending -> Firing -> Normal`).
  - `GET /api/test/error` — returns HTTP `500` (used to verify the 5xx error panel).
  - Disabled by default (`ENABLE_TEST_ENDPOINTS=false`).

