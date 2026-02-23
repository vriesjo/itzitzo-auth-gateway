#!/bin/bash

# Proaktive DB - Tekton Pipeline Creation Script
# This script creates all necessary Tekton resources for the  CI/CD pipeline

set -e
shopt -s expand_aliases
alias kc='kubectl --kubeconfig=/Users/vriesjo/Development/Home/ordoo/cicd/vriesjo-microk8s-config.yaml'

# Colors for output
RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
BLUE='\033[0;34m'
NC='\033[0m' # No Color

# Configuration
NAMESPACE="microservices"
TEKTON_DIR="$(dirname "$0")/tekton"

echo -e "${BLUE}🚀 Creating Itzitzo Auth Gateway Tekton Pipeline${NC}"
echo "======================================"

# Function to check if kc alias is available
check_kubectl() {
    if ! command -v kc &> /dev/null; then
        echo -e "${RED}❌ kc (kubectl alias) not found. Please ensure kubectl is installed and aliased as 'kc'.${NC}"
        exit 1
    fi
}

# Function to check if Tekton is installed
check_tekton() {
    if ! kc get crd pipelines.tekton.dev &> /dev/null; then
        echo -e "${RED}❌ Tekton Pipelines not found in cluster.${NC}"
        echo -e "${YELLOW}Install Tekton Pipelines first:${NC}"
        echo "kc apply --filename https://storage.googleapis.com/tekton-releases/pipeline/1.0.2/release.yaml"
        exit 1
    fi
    echo -e "${GREEN}✅ Tekton Pipelines found${NC}"
}

# Function to check if namespace exists
check_namespace() {
    if ! kc get namespace "$NAMESPACE" &> /dev/null; then
        echo -e "${YELLOW}⚠️  Namespace '$NAMESPACE' does not exist. Creating it...${NC}"
        kc create namespace "$NAMESPACE"
        echo -e "${GREEN}✅ Namespace '$NAMESPACE' created${NC}"
    else
        echo -e "${GREEN}✅ Namespace '$NAMESPACE' already exists${NC}"
    fi
}

# Function to apply Tekton resources
apply_resource() {
    local file=$1
    local resource_type=$2

    if [[ -f "$file" ]]; then
        echo -e "${BLUE}📦 Applying $resource_type...${NC}"
        kc apply -f "$file"
        echo -e "${GREEN}✅ $resource_type applied successfully${NC}"
    else
        echo -e "${RED}❌ File not found: $file${NC}"
        return 1
    fi
}

# Function to create SSH secret if it doesn't exist
create_ssh_secret() {
    if kc get secret ssh-key-secret -n "$NAMESPACE" &> /dev/null; then
        echo -e "${GREEN}✅ SSH secret already exists${NC}"
        return 0
    fi

    echo -e "${YELLOW}⚠️  SSH secret not found. You'll need to create it manually.${NC}"
    echo -e "${BLUE}Run this command after the script completes:${NC}"
    echo "kc create secret generic ssh-key-secret \\"
    echo "  --from-file=ssh-privatekey=~/.ssh/id_rsa \\"
    echo "  --from-file=known_hosts=~/.ssh/known_hosts \\"
    echo "  -n $NAMESPACE"
}

# Main execution
main() {
    echo -e "${BLUE}🔍 Checking prerequisites...${NC}"
    check_kubectl
    check_tekton
    check_namespace

    echo -e "\n${BLUE}📋 Applying Tekton resources...${NC}"

    # Apply resources in dependency order
    apply_resource "$TEKTON_DIR/workspace-pvc.yaml" "Workspace PVC"
    apply_resource "$TEKTON_DIR/task-git-clone.yaml" "Git Clone Task"
    apply_resource "$TEKTON_DIR/task-gradle-build.yaml" "Gradle Build Task"
    apply_resource "$TEKTON_DIR/task-buildah.yaml" "Buildah Task"
    apply_resource "$TEKTON_DIR/pipeline.yaml" "Pipeline"
    apply_resource "$TEKTON_DIR/trigger-template-proaktive.yaml" "Trigger Template"

    echo -e "\n${BLUE}🔍 Verifying resources...${NC}"

    # Verify PVC
    if kc get pvc itzitzo-auth-gateway-source-pvc -n "$NAMESPACE" &> /dev/null; then
        echo -e "${GREEN}✅ PVC created successfully${NC}"
    else
        echo -e "${RED}❌ PVC creation failed${NC}"
    fi

    # Verify Tasks
    TASKS=("git-clone-itzitzo-auth-gateway" "gradle-build-itzitzo-auth-gateway" "buildah-build-itzitzo-auth-gateway")
    for task in "${TASKS[@]}"; do
        if kc get task "$task" -n "$NAMESPACE" &> /dev/null; then
            echo -e "${GREEN}✅ Task '$task' created${NC}"
        else
            echo -e "${RED}❌ Task '$task' creation failed${NC}"
        fi
    done

    # Verify Pipeline
    if kc get pipeline itzitzo-auth-gateway-db-ci-cd -n "$NAMESPACE" &> /dev/null; then
        echo -e "${GREEN}✅ Pipeline 'itzitzo-auth-gateway-ci-cd' created${NC}"
    else
        echo -e "${RED}❌ Pipeline creation failed${NC}"
    fi

    # Verify Trigger Template
    if kc get triggertemplate itzitzo-auth-gateway-template -n "$NAMESPACE" &> /dev/null; then
        echo -e "${GREEN}✅ Trigger Template created${NC}"
    else
        echo -e "${RED}❌ Trigger Template creation failed${NC}"
    fi

    echo -e "\n${BLUE}🔐 Checking SSH secret...${NC}"
    create_ssh_secret

    echo -e "\n${GREEN}🎉 Pipeline setup completed!${NC}"
    echo -e "\n${BLUE}📝 Next steps:${NC}"
    echo "1. If SSH secret doesn't exist, create it:"
    echo "   kc create secret generic ssh-key-secret \\"
    echo "     --from-file=ssh-privatekey=~/.ssh/id_rsa \\"
    echo "     --from-file=known_hosts=~/.ssh/known_hosts \\"
    echo "     -n $NAMESPACE"
    echo ""
    echo "2. Set up container registry authentication (if using private registry):"
    echo "   kc create secret docker-registry ghcr-secret \\"
    echo "     --docker-server=ghcr.io \\"
    echo "     --docker-username=<username> \\"
    echo "     --docker-password=<token> \\"
    echo "     -n $NAMESPACE"
    echo ""
    echo "3. Run the pipeline:"
    echo "   kc apply -f $TEKTON_DIR/pipelinerun.yaml"
    echo ""
    echo "4. Check pipeline status:"
    echo "   kc get pipelinerun -n $NAMESPACE"
    echo ""
    echo "5. View logs:"
    echo "   tkn pipelinerun logs -f -n $NAMESPACE"
    echo "   # or without tkn CLI:"
    echo "   kc logs -f -l tekton.dev/pipelineRun=itzitzo-auth-gateway-ci-cd-run -n $NAMESPACE"
}

# Run main function
main "$@"
