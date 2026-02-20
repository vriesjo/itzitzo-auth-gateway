# Tekton Pipeline - Quick Usage Guide

## 🚀 Quick Start

### 1. Prerequisites

Create SSH key and GitHub Container Registry secrets. 

Namespace `microservices` should already be created by the `create_pipeline.sh` script, 
but if not, you can create it manually with:

```bash
kc create namespace microservices
``` 

```bash
# SSH key for Git access
kc create secret generic ssh-key-secret \
  --from-file=ssh-privatekey=~/.ssh/id_rsa \
  --from-file=known_hosts=~/.ssh/known_hosts \
  -n microservices

# GitHub Container Registry credentials
kubectl create secret docker-registry ghcr-secret \
  --docker-server=ghcr.io \
  --docker-username=vriesjo \
  --docker-password=<your-github-token> \
  -n microservices
  
kubectl annotate secret ghcr-secret -n microservices "tekton.dev/docker-0=https://ghcr.io" 
```

### 2. Deploy Pipeline
```bash
./cicd/create_pipeline.sh
```

### 3. Run Pipeline
```bash
kubectl apply -f cicd/tekton/pipelinerun.yaml
```

### 4. Monitor Pipeline
```bash
# Check status
kubectl get pipelinerun -n microservices

# Follow logs
kubectl logs -f -l tekton.dev/pipelineRun=itzitzo-auth-gateway-ci-cd-run -n microservices
```

## 🛠 Management Commands

### Check Pipeline Status
```bash
kubectl get pipeline,task,pipelinerun -n microservices
```

### Delete pipeline and related resources
```bash
./cicd/delete_pipeline.sh
```

### View Specific Task Logs
```bash
kubectl logs -f -l tekton.dev/task=git-clone-itzitzo-auth-gateway -n microservices
kubectl logs -f -l tekton.dev/task=gradle-build-itzitzo-auth-gateway -n microservices
kubectl logs -f -l tekton.dev/task=buildah-build-itzitzo-auth-gateway -n microservices
```

## 📦 Container Image

After successful pipeline run, your image will be available at:
```
ghcr.io/vriesjo/itzitzo-auth-gateway:0.0.1
```

## 🔧 Troubleshooting

### Common Issues:

1. **SSH Permission Denied**
   - Ensure SSH key has access to the repository
   - Check known_hosts contains github.com

2. **Container Registry Push Failed**
   - Verify GitHub token has package write permissions
   - Check ghcr-secret is created correctly

3. **Build Failed**
   - Check if shadowJar task exists in build.gradle
   - Verify Java 17 compatibility

4. **PVC Issues**
   - Ensure cluster has available storage
   - Check StorageClass is available

### Debug Commands:

```bash
# Check secrets
kubectl get secrets -n microservices

# Check PVC
kubectl get pvc -n microservices

# Describe failed pipeline run
kubectl describe pipelinerun <run-name> -n microservices
```

### How I made it work:

```bash
kc delete task git-clone-itzitzo-auth-gateway -n microservices
kc delete task gradle-build-itzitzo-auth-gateway -n microservices
kc delete task buildah-build-itzitzo-auth-gateway -n microservices
kc delete task helm-deploy-itzitzo-auth-gateway -n microservices
kc delete pipeline itzitzo-auth-gateway-ci-cd -n microservices
kc delete pipelinerun itzitzo-auth-gateway-ci-cd-run -n microservices
```
Apply all resources:

```bash
kc apply -f cicd/tekton/workspace-pvc.yaml
kc apply -f cicd/tekton/trigger-template.yaml
kc apply -f cicd/tekton/task-git-clone.yaml
kc apply -f cicd/tekton/task-gradle-build.yaml
kc apply -f cicd/tekton/task-buildah.yaml
kc apply -f cicd/tekton/task-helm-deploy.yaml
kc apply -f cicd/tekton/pipeline.yaml
kc apply -f cicd/tekton/pipelinerun.yaml
```
Commands I used to check status and logs, etc:

```bash
kc get tasks -n microservices
kc describe task git-clone-itzitzo-auth-gateway -n microservices

kc get taskruns -n microservices
kc get taskrun -n microservices -l tekton.dev/pipelineRun=itzitzo-auth-gateway-ci-cd-run
kc get taskrun itzitzo-auth-gateway-ci-cd-run-clone -n microservices -o jsonpath='{.status.podName}'
kc describe taskrun -n microservices -l tekton.dev/pipelineRun=itzitzo-auth-gateway-ci-cd-run
kc logs itzitzo-auth-gateway-ci-cd-run-build-pod -n microservices -c step-build --tail=500
kc logs itzitzo-auth-gateway-ci-cd-run-build-image-pod -n microservices -c step-build-and-push --tail=500
kc logs itzitzo-auth-gateway-ci-cd-run-helm-deploy-pod -n microservices --tail=500

kc get pipelines -n microservices
kc get pipelineruns -n microservices
kc describe pipelinerun itzitzo-auth-gateway-ci-cd-run -n microservices
kc logs itzitzo-auth-gateway-ci-cd-run-clone-pod -n microservices --all-containers

kc logs itzitzo-auth-gateway-ci-cd-run-clone-pod -n microservices
kc get pod itzitzo-auth-gateway-ci-cd-run-clone-pod -n microservices -o jsonpath='{.status.containerStatuses[0].state.waiting.message}'
kc exec -it itzitzo-auth-gateway-ci-cd-run-clone-pod -n microservices /bin/bash

kc apply -f cicd/tekton/task-buildah.yaml && kc delete pipeline itzitzo-auth-gateway-ci-cd -n microservices && kc delete pipelinerun itzitzo-auth-gateway-ci-cd-run -n microservices --ignore-not-found && kc apply -f cicd/tekton/pipeline.yaml && kc apply -f cicd/tekton/pipelinerun.yaml
kc logs itzitzo-auth-gateway-ci-cd-run-build-image-pod -n microservices -c step-build-and-push --tail=500 || kc logs itzitzo-auth-gateway-ci-cd-run-build-image-pod -n microservices --tail=500
```

Testes the jar locally:
```bash
java -jar build/libs/itzitzo-auth-gateway-all.jar
jar tf build/libs/itzitzo-auth-gateway-all.jar | grep Application.class
```

To test the app from my laptop/Ubuntu host, I needed to tunnel into the cluster:
```bash
k port-forward deployment/itzitzo-auth-gateway 8081:8081 -n microservices -d
```
