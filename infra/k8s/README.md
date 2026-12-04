# Local MicroK8s

Run the auth gateway on the Multipass MicroK8s VM and open it from the Mac.

One pod runs the gateway, Redis, and the OpenTelemetry collector. They share localhost. PostgreSQL is the StatefulSet in namespace `datastores`. The collector exports logs and traces to `obseye` and exposes metrics on port `8889`.

All commands below are from the repository root. Every `kubectl` uses the MicroK8s kubeconfig, not the current context in `~/.kube/config`.

```bash
export KUBECONFIG="$HOME/.kube/microk8s-config"
```

## Prerequisites

- Multipass VM `microk8s-vm` is `Running`.
- `kubectl get nodes` shows `microk8s-vm` as `Ready`.
- Docker is running on the Mac.
- `infra/keys/private_key.pem` and `infra/keys/public_key.pem` exist. Generate them with `infra/keys/generate_rsa_private_public_key_pair.sh` when they do not.

If `kubectl` cannot connect after a VM restart, refresh the kubeconfig. `microk8s config` prints `127.0.0.1`, which the Mac cannot dial.

```bash
IP=$(multipass info microk8s-vm | awk '/IPv4/ {print $2; exit}')
multipass exec microk8s-vm -- sudo microk8s config \
  | sed "s/127.0.0.1/${IP}/" > "$HOME/.kube/microk8s-config"
```

## Build the image

The cluster does not pull this image. Build it on the Mac and import it into MicroK8s.

```bash
./gradlew :service:bootJar
docker build -t docker.io/library/itzitzo-auth-gateway:local .
docker save docker.io/library/itzitzo-auth-gateway:local -o /tmp/itzitzo-auth-gateway.tar
multipass transfer /tmp/itzitzo-auth-gateway.tar microk8s-vm:/tmp/itzitzo-auth-gateway.tar
multipass exec microk8s-vm -- sudo microk8s ctr images import /tmp/itzitzo-auth-gateway.tar
```

The Dockerfile copies `service/build/libs/service.jar`. After a later code change, run the same commands again, then:

```bash
kubectl rollout restart deployment/itzitzo-auth-gateway
```

## Deploy

The JWT secret is created from the PEM files. `PUBLIC_KEY_BASIC_USER` and `PUBLIC_KEY_BASIC_PASSWORD` come from the shell. None of these values are stored in the manifests.

```bash
JWT_PRIVATE_KEY_BASE64=$(grep -v '^-' infra/keys/private_key.pem | tr -d '\n')
JWT_PUBLIC_KEY_BASE64=$(grep -v '^-' infra/keys/public_key.pem | tr -d '\n')
kubectl create secret generic itzitzo-auth-gateway-jwt \
  --from-literal=JWT_PRIVATE_KEY_BASE64="$JWT_PRIVATE_KEY_BASE64" \
  --from-literal=JWT_PUBLIC_KEY_BASE64="$JWT_PUBLIC_KEY_BASE64" \
  --from-literal=PUBLIC_KEY_BASIC_USER="$PUBLIC_KEY_BASIC_USER" \
  --from-literal=PUBLIC_KEY_BASIC_PASSWORD="$PUBLIC_KEY_BASIC_PASSWORD" \
  --dry-run=client -o yaml | kubectl apply -f -

kubectl apply -k infra/k8s
kubectl rollout status deployment/itzitzo-auth-gateway --timeout=180s
kubectl get pods
```

`kubectl apply -k infra/k8s` creates the datastore namespace, PostgreSQL, the gateway Deployment, the Redis volume, and a ConfigMap from `gateway-config.yaml` and `otel-collector-config.yaml`.

## Open it on the Mac

Leave this running:

```bash
kubectl port-forward service/itzitzo-auth-gateway 8080:8080
```

| Check | URL |
|---|---|
| Health | http://localhost:8080/actuator/health |
| Public key | http://localhost:8080/gateway/session/public-key with `Authorization: Basic` |

`{"status":"UP"}` means the process can reach PostgreSQL and Redis. The Hilla UI still runs on the Mac with `./gradlew :ui:bootRun` and calls this forwarded port.

Grafana, when Obseye is in the cluster:

```bash
kubectl port-forward service/obseye 3000:3000
```

Open http://localhost:3000 (`admin` / `admin`). Prometheus scrapes `itzitzo-auth-gateway.default.svc.cluster.local:8889`.

## What is deployed

| Piece | Where |
|---|---|
| Gateway | `http://itzitzo-auth-gateway:8080` inside the cluster. Host port `8080` only while port-forward is running. |
| Redis | `127.0.0.1:6379` in the same pod |
| Collector | `127.0.0.1:4318` in the same pod. Metrics on service port `8889`. |
| PostgreSQL | `postgres.datastores.svc.cluster.local:5432`, database `authgateway`, user `authgateway` |

`gateway-config.yaml` turns the MCP client off and sets the `itzitzo` route protocol to `http`, so the pod can start without Stockio on `127.0.0.1:9090`. Set `spring.ai.mcp.client.enabled` back to `true` and `protocol` back to `mcp` when Stockio is reachable from the pod. Chat still uses Ollama at `localhost:11434` inside the pod, which is not Ollama on the Mac.

Useful checks:

```bash
kubectl logs deployment/itzitzo-auth-gateway -c auth-gateway
kubectl logs deployment/itzitzo-auth-gateway -c otel-collector
kubectl logs statefulset/postgres -n datastores
```
